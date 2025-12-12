package priv.mtj.jjpv;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.ListIterator;
import java.util.concurrent.LinkedBlockingQueue;

import org.colllib.proxies.MulticallProxy;
import org.colllib.util.CollectionUtil;

import priv.mtj.jjpv.ImgStruct.Status;
import priv.mtj.jjpv.ImgStruct.Type;

public final class ImageThreader {
   public static interface ThreaderUpdateListener {
      public void threaderUpdates();
   }

   private static final int MAX_PREP_DISTANCE = 8;

   private ArrayList<ImgStruct>             images; // all structs
   private LinkedBlockingQueue<ImgStruct>   downloadQueue;
   private LinkedBlockingQueue<ImgStruct>   prepQueue;
   private Thread                           downloadThread;
   private Thread                           prepThread;

   private int                              currentViewIndex = -1;

   private MulticallProxy<ThreaderUpdateListener> listeners;
   
   // ltc
   private Connection                       conn;

   public ImageThreader() {
      images = new ArrayList<>();
      downloadQueue = new LinkedBlockingQueue<>();
      prepQueue = new LinkedBlockingQueue<>();

      maybeSetupLongtermCache();
      
      listeners = new MulticallProxy<>(ThreaderUpdateListener.class);

      downloadThread = new Thread(downloadThreadBody, "download thread");
      prepThread = new Thread(prepThreadBody, "prep thread");
      downloadThread.setDaemon(true);
      prepThread.setDaemon(true);
      downloadThread.start();
      prepThread.start();
   }
   
   /**
    * Check, whether the current machine has a configured LTC. If so, init conn.
    */
   private void maybeSetupLongtermCache() {
      try {
         Class.forName("org.postgresql.Driver");
         conn = DriverManager.getConnection("jdbc:postgresql://localhost:5432/ltc", "ltc", "ltc");
         PreparedStatement pstmt = conn.prepareStatement("select count(*) from ltc.longtermcache");
         ResultSet rs = pstmt.executeQuery();
         rs.next();
         rs.close();
         pstmt.close();
      }
      catch(ClassNotFoundException | SQLException e) {
         JJPv.LOG.warn("cannot setup ltc, working without database");
         conn = null;
      }
   }

   public void addThreaderUpdateListener(ThreaderUpdateListener l) {
      listeners.add(l);
   }

   public void removeThreaderUpdateListener(ThreaderUpdateListener l) {
      listeners.remove(l);
   }

   public synchronized void addImage(ImgStruct image) {
      images.add(image);
      if(image.getImageType() == ImgStruct.Type.REMOTE)
         enqueueDownload(image);
      else if(image.getImageType() == ImgStruct.Type.LOCAL)
         if(images.size() <= MAX_PREP_DISTANCE)
            enqueuePrepare(image);
      listeners.getProxyInterface().threaderUpdates();
   }

   private void enqueueDownload(ImgStruct image) {
      downloadQueue.add(image);
   }

   private void enqueuePrepare(ImgStruct image) {
      prepQueue.add(image);
   }

   private Runnable downloadThreadBody = new Runnable() {
      public void run() {
         try {
            while(true) {
               ImgStruct toDown = downloadQueue.take();
               toDown.performDownload(conn);
               if(toDown.getImageType() != ImgStruct.Type.ERROR) {
                  int idx = images.indexOf(toDown);
                  if(currentViewIndex < 0 || Math.abs(currentViewIndex - idx) <= MAX_PREP_DISTANCE)
                     enqueuePrepare(toDown);
               }
               listeners.getProxyInterface().threaderUpdates();
            }
         }
         catch(InterruptedException e) {
            throw new RuntimeException(e);
         }
      }
   };

   private Runnable prepThreadBody = new Runnable() {
      public void run() {
         try {
            while(true) {
               ImgStruct toPrep = prepQueue.take();
               toPrep.prepareImage();
               listeners.getProxyInterface().threaderUpdates();
            }
         }
         catch(InterruptedException e) {
            throw new RuntimeException(e);
         }
      }
   };

   public synchronized void notifyPrepareEnd(ImgStruct imgStruct) {
      notifyAll();
      listeners.getProxyInterface().threaderUpdates();
   }

   public synchronized void dump() {
      System.out.printf("\n%d %d %d\n", images.size(), downloadQueue.size(), prepQueue.size());
      for(int i = 0; i < images.size(); i++)
         System.out.printf("%02d: %s %s %s\n", i, images.get(i).getOrigLocation(), images.get(i).getImageType(), images.get(i).getStatus());
   }

   public int getImageCount() {
      return images.size();
   }

   public int getDownloadedImageCount() {
      int cnt = 0;
      for(ImgStruct im : images)
         if(CollectionUtil.in(im.getStatus(), Status.PRESENT, Status.READY, Status.PREPARING))
            cnt++;
      return cnt;
   }

   public ImgStruct.Status getStatusAt(int i) {
      return images.get(i).getStatus();
   }

   public ImgStruct getImageAt(int i) {
      return images.get(i);
   }

   public synchronized int getCurrentIndex() {
      return currentViewIndex;
   }

   public synchronized void setCurrentIndex(int index) {
      this.currentViewIndex = index;

      int n = images.size();

      ArrayList<Integer> prepIndices = new ArrayList<>();
      for(int i = -MAX_PREP_DISTANCE; i <= MAX_PREP_DISTANCE; i++)
         prepIndices.add((currentViewIndex + i + n) % n);

      //System.out.println("Threader: setCurrIndex " + index + " => pi = " + prepIndices);
      for(int i = 0; i < n; i++) {
         ImgStruct im = images.get(i);
         if(CollectionUtil.in(im.getStatus(), Status.PREPARING, Status.READY) && !prepIndices.contains(i)) {
            im.unloadImage();
            //System.out.println("Threader: unloading at " + i);
         }
         else if(im.getStatus() == Status.PRESENT && prepIndices.contains(i)) {
            enqueuePrepare(im);
            //System.out.println("Threader: enqueue prep at " + i);
         }
      }
      listeners.getProxyInterface().threaderUpdates();
   }
   
   public int saveAllHttpToDir(File targetDir, int batchNo) {
      int n = 0;
      for(ImgStruct img : images)
         if(img.getImageType() == Type.REMOTE && CollectionUtil.in(img.getStatus(), Status.PRESENT, Status.PREPARING, Status.READY))
            if(batchNo == -1 || img.getBatchNumber() == batchNo)
               if(img.copyLocalFileToDir(targetDir))
                  n++;
      return n;
   }
   
   public boolean hasMultipleBatches() {
      return images.stream().map(i -> i.getBatchNumber()).distinct().count() > 1;
   }

   public synchronized int removeBatch(int batchNumber) {
      for(ListIterator<ImgStruct> i = images.listIterator(); i.hasNext(); ) {
         ImgStruct ic = i.next();
         if(ic.getBatchNumber() == batchNumber) {
            i.remove();
            downloadQueue.remove(ic);
            prepQueue.remove(ic);
         }
      }
      int nextIdx = 0;
      for(int i = 0; i < images.size(); i++)
         if(images.get(i).getBatchNumber() > batchNumber)
            nextIdx = i;
      
      ImgStruct nextImg = images.get(nextIdx);
      if(nextImg.getStatus() == Status.PRESENT) {
         boolean inPrep = false;
         for(ImgStruct im : prepQueue)
            if(im == nextImg)
               inPrep = true;
         if(!inPrep)
            prepQueue.add(nextImg);
      }
      
      listeners.getProxyInterface().threaderUpdates();
      return nextIdx;
   }
}
