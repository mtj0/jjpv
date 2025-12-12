package priv.mtj.jjpv;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.MalformedURLException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URL;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.ListIterator;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import javax.swing.JOptionPane;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.colllib.datastruct.AutoInitMap;
import org.colllib.factories.Factory;
import org.colllib.util.CollectionUtil;

public class JJPv {
   public static final String   VERSION = "0.1";
   public static final int      SOCK_PORT = 53711;
   private static final Charset UTF_8 = Charset.forName("UTF-8");

   private static ImageThreader  thr;
   private static AtomicInteger  batchNo = new AtomicInteger(0);

   public static final Logger LOG = LogManager.getLogger(JJPv.class);

   public static void main(String[] args) {
      if(args.length == 0) {
         JOptionPane.showMessageDialog(null, "No images given", "JJPv - Error", JOptionPane.ERROR_MESSAGE);
         return;
      }

      boolean standalone = false;
      List<String> alist = CollectionUtil.addAll(new ArrayList<String>(), args);
      OUTER: for(ListIterator<String> li = alist.listIterator(); li.hasNext(); ) {
         String arg = li.next();
         if(arg.startsWith("-")) {
            li.remove();
            switch(arg) {
            case "--":
               break OUTER;
            case "--standalone": case "-s":
               standalone = true;
               break;
            default:
               System.err.println("Unknown flag " + arg);
               break;
            }
         }
      }

      try {
         alist = cleanupAndExpandArgumentList(alist);
      }
      catch(Exception e) {
         JOptionPane.showMessageDialog(null, "IOException reading arguments: " + e.getMessage(), "JJPv - Error", JOptionPane.ERROR_MESSAGE);
         return;
      }

      LOG.info("Standalone mode is " + standalone);
      if(!standalone) {
         try(
            Socket sock = new Socket((String) null, SOCK_PORT);
            BufferedWriter wr = new BufferedWriter(
               new OutputStreamWriter(sock.getOutputStream(), UTF_8));
            ) {
            String processIdent = "jjpv_" + System.currentTimeMillis();
            for(String s : args) {
               wr.write(processIdent + "\t" + s);
               wr.newLine();
            }
            System.out.println("Input written to IPC socket - leaving");
            return;
         }
         catch(IOException e) {
            //System.out.println("Opening IPC socket on " + SOCK_PORT);
         }
      }

      LOG.info("starting image threader");
      thr = new ImageThreader();

      alist.forEach(s -> {
         LOG.info("add image: " + s);
         thr.addImage(new ImgStruct(s, thr, batchNo.get()));
      });

      if(!standalone) {
         ServerSocket ssock = null;
         Thread sockReadThread = null;
         try {
            ssock = new ServerSocket(SOCK_PORT);
            sockReadThread = new Thread(new SockReader(ssock, thr));
            sockReadThread.setDaemon(true);
            sockReadThread.start();
         }
         catch(IOException e) {
            System.err.println("Couldn't open server socket: " + e.getMessage());
         }
      }

      PicviewMainwin pv = new PicviewMainwin(thr);
      pv.setVisible(true);
   }


   private static class PathOrUrl {
      public final Path   path;
      public final URL    url;

      public PathOrUrl(String representation) {
         try {
            if(representation.startsWith("http:") || representation.startsWith("https:")) {
               url = new URL(representation);
               path = null;
            }
            else {
               url = null;
               path = Paths.get(representation);
            }
         }
         catch(MalformedURLException e) {
            throw new RuntimeException(e);
         }
      }

      public PathOrUrl(Path p) {
         this.path = p;
         this.url = null;
      }

      @Override
      public String toString() {
         return path != null ? path.toString() : url.toExternalForm();
      }
   }


   private static List<String> cleanupAndExpandArgumentList(List<String> alist) throws IOException {
      List<PathOrUrl> res = alist.stream()
         .map(PathOrUrl::new)
         .collect(Collectors.toList());

      // if called with a single local file, read the complete directory and
      // make a sensible list of all images
      if(res.size() == 1 && res.get(0).path != null && Files.exists(res.get(0).path)) {
         Path af = res.get(0).path;
         Path dir = Files.isDirectory(af) ? af : af.getParent();
         if(dir == null)
            dir = Paths.get(".");
         if(Files.exists(dir) && Files.isReadable(dir)) {
            List<Path> imgsInDir = Files.list(dir)
               .filter(p -> isImageFile(p))
               .sorted((a, b) -> a.getFileName().toString().compareToIgnoreCase(b.getFileName().toString()))
               .collect(Collectors.toList());
            if(!imgsInDir.isEmpty()) {
               int ai = imgsInDir.indexOf(af);
               if(ai < 0 && Files.isDirectory(af))
                  ai = 0;
               if(ai >= 0) {
                  ArrayList<Path> tmp = new ArrayList<>();
                  tmp.addAll(imgsInDir.subList(ai, imgsInDir.size()));
                  tmp.addAll(imgsInDir.subList(0, ai));
                  res.clear();
                  tmp.stream()
                     .map(PathOrUrl::new)
                     .collect(Collectors.toCollection(() -> res));
               }
            }
         }
      }

      List<PathOrUrl> tmp = expandDirectories(res);
      res.clear();
      res.addAll(tmp);

      return res.stream().map(PathOrUrl::toString).collect(Collectors.toList());
   }

   private static List<PathOrUrl> expandDirectories(List<PathOrUrl> paths) {
      // replace all directories with a list of their image files
      return paths.stream()
         .flatMap(s -> expandDirectory(s))
         .collect(Collectors.toList());
   }

   private static boolean isImageFile(Path p) {
      Path fileName = p.getFileName();
      if (fileName == null)
         return false;
      String[] tags = { ".jpg", ".jpeg", ".png", ".gif", ".tiff", ".tif", ".webp" };
      String name = fileName.toString().toLowerCase();
      return Arrays.stream(tags).filter(s -> name.endsWith(s)).findAny().isPresent();
   }

   private static Stream<PathOrUrl> expandDirectory(PathOrUrl path) {
      if(path.path != null && Files.isDirectory(path.path) && Files.isReadable(path.path)) {
         try {
            return Files.list(path.path)
               .filter(p -> isImageFile(p))
               .sorted((a, b) -> a.getFileName().toString().compareToIgnoreCase(b.getFileName().toString()))
               .map(PathOrUrl::new);
         }
         catch(IOException e) {
            throw new RuntimeException(e);
         }
      }
      else
         return Stream.of(path);
   }

   private static class SockReader implements Runnable {
      private final ServerSocket    ssock;
      private final ImageThreader   thr;

      public SockReader(ServerSocket ssock, ImageThreader thr) {
         this.ssock = ssock;
         this.thr = thr;
      }

      @Override
      public void run() {
         AutoInitMap<String, Integer> batchLookup = new AutoInitMap<>(new Factory<Integer>() {
            @Override
            public Integer create() {
               return batchNo.incrementAndGet();
            }
         });
         while(true) {
            try (
               Socket client = ssock.accept();
               BufferedReader rd = new BufferedReader(
                  new InputStreamReader(client.getInputStream(), UTF_8));
               ) {
               String l;
               while((l = rd.readLine()) != null) {
                  String[] parts = l.split("\t");
                  thr.addImage(new ImgStruct(parts[1], thr, batchLookup.get(parts[0])));
               }
            }
            catch(IOException e) {
               throw new RuntimeException(e);
            }
         }
      }
   }

   public static void addNewBatchFromPaths(List<Path> asPaths) {
      List<PathOrUrl> pouList = asPaths.stream().map(PathOrUrl::new).collect(Collectors.toList());

      List<PathOrUrl> expanded = expandDirectories(pouList);
      List<PathOrUrl> filtered = expanded.stream()
         .filter(pou -> pou.path == null || isImageFile(pou.path))
         .collect(Collectors.toList());
      if(!filtered.isEmpty()) {
         int batch = batchNo.incrementAndGet();
         filtered.forEach(p -> {
            LOG.info("add image: " + p.toString());
            thr.addImage(new ImgStruct(p.toString(), thr, batch));
         });
      }
   }
}
