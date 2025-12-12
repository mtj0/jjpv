package priv.mtj.jjpv;

import java.awt.Dimension;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.StringWriter;
import java.net.HttpURLConnection;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLConnection;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.Iterator;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.stream.ImageInputStream;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLHandshakeException;
import javax.swing.JOptionPane;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerConfigurationException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.TransformerFactoryConfigurationError;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;

import org.colllib.util.CollectionUtil;
import org.jsoup.Connection.Response;
import org.jsoup.Jsoup;
import org.w3c.dom.Node;

/*
 * n:   zoom to normal size
 * f:   zoom to fit window
 * W:   zoom so, that width fits window
 * H:   zoom so, that height fits window
 * d:   zoom to double original size
 * h:   zoom to half original size
 * z:   zoom 1 step in
 * Z:   zoom 1 step out
 */

public class ImgStruct {
   private static Transformer transformer;

   static {
      try {
         transformer = TransformerFactory.newInstance().newTransformer();
         transformer.setOutputProperty(OutputKeys.INDENT, "yes");
         transformer.setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "2");
      }
      catch(TransformerConfigurationException | IllegalArgumentException | TransformerFactoryConfigurationError e) {
         e.printStackTrace(System.err);
         transformer = null;
      }
   }

   public static enum Type {
      LOCAL,
      REMOTE,
      ERROR
   };
   public static enum Status {
      IDLE,        // Not doing anything
      DOWNLOADING, // Copying remote http to local file
      PRESENT,     // We have a local file
      PREPARING,   // Toolkit.prepareImage has been called, but not finished yet
      READY,       // Toolkit.prepareImage is done, we can render to screen
      ERROR        // Bäm
   };

   private String        origLocation;
   private ImageThreader threader;
   private int           batchNumber;
   private File          localFile;
   private URL           remoteLocation;
   private String        referer;
   private Type          imageType;
   private BufferedImage image;
   private Dimension     origDimension;
   private Status        status;
   @SuppressWarnings("unused")
   private String        errorMessage;

   private String        meta;

   public ImgStruct(String origLocation, ImageThreader threader, int batchNumber) {
      this.origLocation = origLocation;
      this.threader = threader;
      this.batchNumber = batchNumber;

      // local file or remote URL?
      File f = new File(origLocation);
      if(f.exists()) {
         localFile = f;
         imageType = Type.LOCAL;
         status = Status.PRESENT;
      }
      else {
         try {
            int bslIdx = origLocation.indexOf('\\');
            if(bslIdx > 0) {
               referer = origLocation.substring(bslIdx + 1);
               origLocation = origLocation.substring(0, bslIdx);
            }
            remoteLocation = new URL(origLocation);
            imageType = Type.REMOTE;
            status = Status.IDLE;
         }
         catch(MalformedURLException e) {
            imageType = Type.ERROR;
            status = Status.ERROR;
         }
      }
   }

   public Type getImageType() {
      return imageType;
   }

   public Status getStatus() {
      return status;
   }

   public String getOrigLocation() {
      return origLocation;
   }

   public BufferedImage getImage() {
      return image;
   }

   public Dimension getOrigDimension() {
      return origDimension;
   }

   public int getBatchNumber() {
      return batchNumber;
   }

   public String getMeta() {
      return meta;
   }

   /**
    * Called by threader from downloader thread
    * @param conn
    */
   public void performDownload(Connection conn) {
      if(imageType == Type.REMOTE) {
         JJPv.LOG.info("Start download of " + remoteLocation.toExternalForm());

         // check, whether we already have it in the cache
        if(conn != null) {
           try {
              PreparedStatement pstmt = conn.prepareStatement("select content from ltc.longtermcache where uri = ?");
              pstmt.setString(1, remoteLocation.toExternalForm());
              ResultSet rs = pstmt.executeQuery();
              File tempFile = File.createTempFile("img", ".tmp");
              tempFile.deleteOnExit();
              if(rs.next()) {
                 Files.copy(rs.getBinaryStream(1), tempFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
                 rs.close();
                 pstmt.close();
                 pstmt = conn.prepareStatement("update ltc.longtermcache set accessed = ? where uri = ?");
                 pstmt.setTimestamp(1, new Timestamp(System.currentTimeMillis()));
                 pstmt.setString(2, remoteLocation.toExternalForm());
                 pstmt.executeUpdate();
                 pstmt.close();
                 localFile = tempFile;
                 status = Status.PRESENT;

                 JJPv.LOG.info(remoteLocation.toExternalForm() + " pulled from ltc");
                 return;
              }
              rs.close();
              pstmt.close();
           }
           catch(SQLException | IOException e) {
              JJPv.LOG.error("error trying to read/access ltc", e);
           }
        }

        // No -> download
         try {
            status = Status.DOWNLOADING;
            File tempFile = doDownload();
            localFile = tempFile;
            status = Status.PRESENT;

            // ... and if cache is active: store
            if(conn != null) {
               try {
                  PreparedStatement pstmt = conn.prepareStatement("insert into ltc.longtermcache (uri, created, accessed, content) values (?, ?, ?, ?)");
                  Timestamp now = new Timestamp(System.currentTimeMillis());
                  pstmt.setString(1, remoteLocation.toExternalForm());
                  pstmt.setTimestamp(2, now);
                  pstmt.setTimestamp(3, now);
                  pstmt.setBinaryStream(4, new FileInputStream(tempFile));
                  pstmt.executeUpdate();
                  System.out.println(remoteLocation.toExternalForm() + " pushed to ltc");
               }
               catch(SQLException | IOException e) {
                  System.err.println("error trying to read/access ltc: " + e);
               }
            }
         }
         catch(IOException e) {
            JJPv.LOG.error("connection to " + remoteLocation.toExternalForm() + " failed", e);
            e.printStackTrace();
            imageType = Type.ERROR;
            status = Status.ERROR;
            errorMessage = "Failed to copy remote image: " + e.getMessage();
         }
      }
      // gibt's einen else-Fall?
   }

   /**
    * Download
    *
    * @return das Temporäre File
    * @throws IOException
    */
   private File doDownload() throws IOException {
      try {
         JJPv.LOG.info("open connection to " + remoteLocation.toExternalForm());
         URLConnection connection = remoteLocation.openConnection();
         if(referer != null) {
            JJPv.LOG.info("connection to " + remoteLocation.toExternalForm() + ": set referer to " + referer);
            connection.addRequestProperty("Referer", referer);
         }
         connection.connect();

         int sc = getStatusCode(connection);
         JJPv.LOG.info("connection to " + remoteLocation.toExternalForm() + ": status code is " + sc);

         if(sc >= 300 && sc < 400) {
            String redirectTo = connection.getHeaderField("Location");
            JJPv.LOG.info("connection to " + remoteLocation.toExternalForm() + ": redirect Location is " + redirectTo);
            remoteLocation = new URL(redirectTo);
            return doDownload();
         }

         JJPv.LOG.info("connection to " + remoteLocation.toExternalForm() + ": open stream");
         InputStream is = connection.getInputStream();
         File tempFile = File.createTempFile("img", ".tmp");
         tempFile.deleteOnExit();
         OutputStream os = new FileOutputStream(tempFile);
         byte[] buf = new byte[1024];
         int n, total = 0;
         while((n = is.read(buf)) > 0) {
            os.write(buf, 0, n);
            total += n;
         }
         is.close();
         os.close();
         JJPv.LOG.info("connection to " + remoteLocation.toExternalForm() + ": ready [" + total + " bytes read]");
         return tempFile;
      }
      catch(SSLHandshakeException e) {
         JJPv.LOG.error("SSL handshake failed");
         if(remoteLocation.getProtocol().equals("https")) {
            JJPv.LOG.error("perform fallback to http");
            remoteLocation = new URL(remoteLocation.toExternalForm().replaceFirst("https", "http"));
            return doDownload();
         }
         else {
            JJPv.LOG.error("SSL handshake exception for non-https...?");
            throw new IOException(e);
         }
      }
   }

   private int getStatusCode(URLConnection conn) throws IOException {
      if(conn instanceof HttpURLConnection)
         return ((HttpURLConnection) conn).getResponseCode();
      else if(conn instanceof HttpsURLConnection)
         return ((HttpsURLConnection) conn).getResponseCode();
      return -1;
   }

   /**
    * Download via JSoup
    *
    * @return das Temporäre File
    * @throws IOException
    */
   @SuppressWarnings("unused")
   private File doDownloadJsoup() throws IOException {
      try {
         JJPv.LOG.info("open connection to " + remoteLocation.toExternalForm());

         org.jsoup.Connection connection = Jsoup.connect(remoteLocation.toExternalForm())
            //.header("User-Agent:", "Mozilla/5.0 (Windows NT 10.0; WOW64; rv:46.0) Gecko/20100101 Firefox/46.0")
            //.header("Accept-Language", "en-US,en;q=0.5")
            //.header("Accept-Encoding", "gzip")
            //.header("DNT", "1")
            .ignoreContentType(true)
            .followRedirects(true);

         if(referer != null) {
            JJPv.LOG.info("connection to " + remoteLocation.toExternalForm() + ": set referer to " + referer);
            connection = connection.header("Referer", referer);
         }

         Response resp = connection.execute();
         JJPv.LOG.info("connection to " + remoteLocation.toExternalForm() + ": get body");
         byte[] b = resp.bodyAsBytes();

         File tempFile = File.createTempFile("img", ".tmp");
         tempFile.deleteOnExit();
         OutputStream os = new FileOutputStream(tempFile);
         os.write(b, 0, b.length);
         os.close();
         JJPv.LOG.info("connection to " + remoteLocation.toExternalForm() + ": ready [" + b.length + " bytes read]");

         return tempFile;
      }
      catch(SSLHandshakeException e) {
         JJPv.LOG.error("SSL handshake failed");
         if(remoteLocation.getProtocol().equals("https")) {
            JJPv.LOG.error("perform fallback to http");
            remoteLocation = new URL(remoteLocation.toExternalForm().replaceFirst("https", "http"));
            return doDownload();
         }
         else {
            JJPv.LOG.error("SSL handshake exception for non-https...?");
            throw new IOException(e);
         }
      }
   }


   public void prepareImage() {
      status = Status.PREPARING;
      try(ImageInputStream iis = ImageIO.createImageInputStream(localFile)) {
         Iterator<ImageReader> readers = ImageIO.getImageReaders(iis);
         if(readers.hasNext()) {
            ImageReader reader = readers.next();
            reader.setInput(iis, true);
            image = reader.read(0);
            origDimension = new Dimension(image.getWidth(), image.getHeight());
            IIOMetadata metadata = reader.getImageMetadata(0);
            extractMetadata(metadata);
            status = Status.READY;
         }
         else {
            status = Status.ERROR;
         }
      }
      catch(IOException e) {
         // Fallback to previous more robust version
         prepareImage_old();
         return;
      }
      threader.notifyPrepareEnd(this);
   }


   public void prepareImage_old() {
      status = Status.PREPARING;
      try {
         image = ImageIO.read(localFile);
         origDimension = new Dimension(image.getWidth(), image.getHeight());
         status = Status.READY;
      }
      catch(IOException e) {
         status = Status.ERROR;
         throw new RuntimeException(e);
      }
      threader.notifyPrepareEnd(this);
   }

   private void extractMetadata(IIOMetadata metadata) {
      if(metadata == null) {
         meta = "<none>";
         return;
      }
      if(transformer == null) {
         meta = "<xml setup error>";
         return;
      }
      try {
         StringWriter allOut = new StringWriter();

         String[][] mdf = {
            metadata.getMetadataFormatNames(),
            metadata.getExtraMetadataFormatNames()
         };
         for(String[] namesList : mdf) {
            if(namesList != null) {
               for(String name : namesList) {
                  Node asTree = metadata.getAsTree(name);
                  DOMSource source = new DOMSource(asTree);
                  StreamResult result = new StreamResult(allOut);
                  transformer.transform(source, result);
                  allOut.write('\n');
               }
            }
         }

         meta = allOut.toString();
      }
      catch(Exception e) {
         e.printStackTrace(System.err);
         meta = "<error formatting>";
      }
   }

   /**
    * Called by threader to free memory
    */
   public synchronized void unloadImage() {
      if(imageType == Type.ERROR || status == Status.ERROR)
         return;
      if(CollectionUtil.in(status, Status.PREPARING, Status.READY)) {
         image = null;
         status = Status.PRESENT;
      }
   }

   public boolean copyLocalFileToDir(File dir) {
      Path dst = dir.toPath().resolve(remoteLocation.toString().substring(remoteLocation.toString().lastIndexOf('/') + 1));
      try {
         Files.copy(localFile.toPath(), dst);
         return true;
      }
      catch(IOException e) {
         JOptionPane.showMessageDialog(null, "Saving of file " + dst + " failed:\n" + e.getMessage());
         return false;
      }
   }

   @Override
   public int hashCode() {
      final int prime = 31;
      int result = 1;
      result = prime * result + batchNumber;
      result = prime * result
         + ((origLocation == null) ? 0 : origLocation.hashCode());
      return result;
   }

   @Override
   public boolean equals(Object obj) {
      if(this == obj)
         return true;
      if(obj == null)
         return false;
      if(getClass() != obj.getClass())
         return false;
      ImgStruct other = (ImgStruct) obj;
      if(batchNumber != other.batchNumber)
         return false;
      if(origLocation == null) {
         if(other.origLocation != null)
            return false;
      }
      else if(!origLocation.equals(other.origLocation))
         return false;
      return true;
   }
}
