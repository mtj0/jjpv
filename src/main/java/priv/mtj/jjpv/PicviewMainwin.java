package priv.mtj.jjpv;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Container;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Frame;
import java.awt.Graphics;
import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;
import java.awt.Image;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.color.ColorSpace;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.awt.dnd.DnDConstants;
import java.awt.dnd.DropTarget;
import java.awt.dnd.DropTargetAdapter;
import java.awt.dnd.DropTargetDropEvent;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;
import java.awt.geom.AffineTransform;
import java.awt.image.AffineTransformOp;
import java.awt.image.BufferedImage;
import java.awt.image.BufferedImageOp;
import java.awt.image.ColorConvertOp;
import java.awt.image.ColorModel;
import java.awt.image.ConvolveOp;
import java.awt.image.ImageObserver;
import java.awt.image.Kernel;
import java.awt.image.RescaleOp;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.prefs.Preferences;
import java.util.stream.Collectors;

import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JSeparator;
import javax.swing.JTextArea;
import javax.swing.Popup;
import javax.swing.PopupFactory;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

import org.colllib.datastruct.Pair;
import org.colllib.filter.Filter;
import org.colllib.util.CollectionUtil;
import org.colllibui.beanmeta.BeanEdit;
import org.colllibui.beanmeta.BeanEdit.EditComponent;
import org.colllibui.swing.PopupMenuAdapter;

import com.smardec.mousegestures.MouseGestures;
import com.smardec.mousegestures.MouseGesturesListener;

import priv.mtj.jjpv.ImgStruct.Status;

// Nice site: http://www.java2s.com/Code/Java/Advanced-Graphics/BluranImage.htm

// Notes der ersten Testläufe:
// - Warteanzeige bei Switch / Scale
//TODO funktionen
// - crop?
//
//TODO features
// - Auto-raise (always on top)
// - statusleiste in Funktion setzen
// - Central error handler (Dialog vorinitialisieren, um auf OOM vorbereitet zu sein)
// - Memory Monitor
// - Visuelles Feedback bei der Arbeit (busy cursor oder sowas)
// - !!! "Save to Dir", um die Tempfiles zu retten (kann ja sein, daß man ein
//        wirklich gutes Pictorial sieht...)
//        -> Möglichkeit, Benennungsschema anzugeben, visuelles Feedback!
// - Thumbnail-Overview mit Navigationsmöglichkeit per Maus und Tastatur
//
// TODO race-condition-breaker beim Start: wenn der Transfer auf eine andere
//   Instanz schiefgegangen ist, dann aber das ServerSocket nicht geöffnet
//   werden kann, Transfer erneut versuchen (kann ja sein, daß in der
//   Zwischenzeit eine andere Instanz gestartet wurde)
//
// TODO (maybe)
// - Windows TaskBar-Progress, see http://stackoverflow.com/questions/7165484/task-bar-progress
//   -> http://nativelibs4java.sourceforge.net/bridj/api/stable/index.html?org/bridj/cpp/com/shell/ITaskbarList3.html
public class PicviewMainwin extends JFrame {
   private static final long serialVersionUID = 6061322987224387981L;

   /* predefined scale dimensions for "+" and "-" in percent */
   private static final Integer[] scaleDims = new Integer[] { 10, 25, 50, 75, 100, 150, 200, 250, 300, 500 };

   /* scale to fit constants */
   private enum ScaleToFitAxis {
      WIDTH  { @Override public double combine(double widthFactor, double heightFactor) { return widthFactor; }},
      HEIGHT { @Override public double combine(double widthFactor, double heightFactor) { return heightFactor; }},
      BOTH   { @Override public double combine(double widthFactor, double heightFactor) { return Math.min(widthFactor, heightFactor); }};
      public abstract double combine(double widthFactor, double heightFactor);
   }

   /* flip axis */
   private enum FlipAxis {
      HORIZONTAL {
         @Override
         public BufferedImageOp getTransform(Image image) {
            AffineTransform tx = AffineTransform.getScaleInstance(-1, 1);
            tx.translate(-image.getWidth(null), 0);
            return new AffineTransformOp(tx, AffineTransformOp.TYPE_NEAREST_NEIGHBOR);
         }
      },
      VERTICAL {
         @Override
         public BufferedImageOp getTransform(Image image) {
            AffineTransform tx = AffineTransform.getScaleInstance(1, -1);
            tx.translate(0, -image.getHeight(null));
            return new AffineTransformOp(tx, AffineTransformOp.TYPE_NEAREST_NEIGHBOR);
         }
      };
      public abstract BufferedImageOp getTransform(Image image);
   }

   private ImageThreader threader;
   private int           fnIndex;  // Index into filenames for current file or -1
   private ImgCmp        imgComp;
   private Cursor        blankCursor;
   private Cursor        defaultCursor;
   private long          lastMouseMoveSysTime;
   private Timer         cursorBlankTimer;
   private ThumbnailCmp  thumbnailCmp;
   private boolean       autofit = false;

   @SuppressWarnings("deprecation") // Gestures funktionieren nur mit BUTTON2_MASK, nicht mit BUTTON2_DOWN_MASK
   public PicviewMainwin(ImageThreader threader) {
      this.threader = threader;

      setDefaultCloseOperation(EXIT_ON_CLOSE);
      setInitialSize(getPrefsBean());
      try {
         Image winicon = Toolkit.getDefaultToolkit().getImage(
            getClass().getClassLoader().getResource("jpview.png"));
         setIconImage(winicon);
      }
      catch(Exception e) {
         e.printStackTrace();
      }
      imgComp = new ImgCmp();
      Container cp = getContentPane();
      cp.setLayout(new MouseBasedLayout(cp));
      cp.add(new StatusTracker(threader, this), MouseBasedLayout.BORDER);
      cp.add(imgComp, MouseBasedLayout.MAIN);
      validate();
      imgComp.validate();

      SwingUtilities.invokeLater(new Runnable() {
         @Override
         public void run() {
            fnIndex = -1;
            nextImage(1);
         }
      });
      addKeyListener(keyListener);
      cp.addMouseListener(popupMenuListener);

      // Declare transparent image as cursor, add a timer to blank cursor after
      // 2 secs and a mouse motion listerner to restore orig cursor on movement
      blankCursor = Toolkit.getDefaultToolkit().createCustomCursor(
         new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB),
         new Point(0, 0),
         "blank cursor");
      defaultCursor = cp.getCursor();
      lastMouseMoveSysTime = System.currentTimeMillis();
      cursorBlankTimer = new Timer(500, cursorBlankTimerAction);
      cursorBlankTimer.setRepeats(true);
      cursorBlankTimer.start();
      cp.addMouseMotionListener(restoreCursor);

      DropTarget dt = new DropTarget(this, dropTargetAdapter);
      setDropTarget(dt);
      dt.setActive(true);

      threader.addThreaderUpdateListener(this::updateImageInfo);

      MouseGestures mouseGestures = new MouseGestures();
      mouseGestures.setMouseButton(MouseEvent.BUTTON2_MASK);
      mouseGestures.addMouseGesturesListener(new MouseGesturesListener() {
         @Override
         public void gestureMovementRecognized(String gesture) {
            //System.out.println("Recog: " + gesture);
         }

         @Override
         public void processGesture(String gesture) {
            //System.out.println("Process: " + gesture);
            if(gesture.equals("DL"))
               PicviewMainwin.this.setState(Frame.ICONIFIED);
         }
      });
      mouseGestures.start();
   }

   private MouseMotionAdapter restoreCursor = new MouseMotionAdapter() {
      @Override
      public void mouseMoved(MouseEvent e) {
         if(getContentPane().getCursor() != defaultCursor)
            getContentPane().setCursor(defaultCursor);
         lastMouseMoveSysTime = System.currentTimeMillis();
      }
   };

   private ActionListener cursorBlankTimerAction = new ActionListener() {
      @Override
      public void actionPerformed(ActionEvent e) {
         if(getContentPane().getCursor() != blankCursor && lastMouseMoveSysTime < System.currentTimeMillis() - 2000)
            getContentPane().setCursor(blankCursor);
      }
   };
   private PrefsBean getPrefsBean() {
      Preferences rt = Preferences.userNodeForPackage(getClass());
      return PrefsBean.fromPrefs(rt);
   }

   private PopupMenuAdapter popupMenuListener = new PopupMenuAdapter() {
      @Override
      public void popupMenuAction(MouseEvent e) {
         JPopupMenu pop = new JPopupMenu() {
            {
               setLightWeightPopupEnabled(false);
            }
            @Override
            public void setVisible(boolean b) {
               super.setVisible(b);
               if(b)
                  SwingUtilities.getWindowAncestor(this).setOpacity(0.75f);
            }
         };
         pop.add(editPrefsAction);
         pop.add(showCheatSheetAction);
         pop.add(saveToDirAction);
         if(threader.hasMultipleBatches())
            pop.add(saveCurrBatchToDirAction);
         pop.add(toggleFullScreenAction);

         if(threader.hasMultipleBatches()) {
            pop.add(new JSeparator());
            pop.add(removeCurrBatchAction);
         }
         pop.add(showImageList);
         pop.add(freeScaling);
         pop.add(showMeta);

         pop.add(new JSeparator());
         pop.add(showLog);
         pop.add(new JSeparator());
         pop.add(exitAction);
         pop.show(PicviewMainwin.this, e.getX(), e.getY());
      }
   };

   private Action editPrefsAction = new AbstractAction("Preferences") {
      @Override
      public void actionPerformed(ActionEvent e) {
         PrefsBean pb = getPrefsBean();
         EditComponent ec = BeanEdit.getEditComponent(pb);
         if(JOptionPane.showConfirmDialog(
            PicviewMainwin.this,
            ec,
            "Preferences",
            JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
            PrefsBean.toPrefs(pb, Preferences.userNodeForPackage(getClass()));
            setInitialSize(pb);
         }
      }
   };

   private Action saveToDirAction = new AbstractAction("Save tempfiles to ...") {
      @Override
      public void actionPerformed(ActionEvent e) {
         JFileChooser ch = new JFileChooser();
         ch.setDialogType(JFileChooser.SAVE_DIALOG);
         ch.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
         if(ch.showOpenDialog(PicviewMainwin.this) == JFileChooser.APPROVE_OPTION) {
            File target = ch.getSelectedFile();
            int saved = threader.saveAllHttpToDir(target, -1);
            JOptionPane.showMessageDialog(PicviewMainwin.this, saved + " files saved");
         }
      }
   };

   private Action saveCurrBatchToDirAction = new AbstractAction("Save tempfiles to (current batch only) ...") {
      @Override
      public void actionPerformed(ActionEvent e) {
         JFileChooser ch = new JFileChooser();
         ch.setDialogType(JFileChooser.SAVE_DIALOG);
         ch.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
         if(ch.showOpenDialog(PicviewMainwin.this) == JFileChooser.APPROVE_OPTION) {
            File target = ch.getSelectedFile();
            int saved = threader.saveAllHttpToDir(target, imgComp.currIm.getBatchNumber());
            JOptionPane.showMessageDialog(PicviewMainwin.this, saved + " files saved");
         }
      }
   };

   private Action removeCurrBatchAction = new AbstractAction("Remove Current Batch") {
      @Override
      public void actionPerformed(ActionEvent e) {
         int newIndex = threader.removeBatch(imgComp.currIm.getBatchNumber());
         nextImage(newIndex - fnIndex);
      }
   };

   private Action showLog = new AbstractAction("Show Log") {
      @Override
      public void actionPerformed(ActionEvent e) {
         JTextArea ta = new JTextArea(InMemRotAppender.INSTANCE.asString());
         ta.setEditable(false);
         JScrollPane sp = new JScrollPane(ta);
         sp.setPreferredSize(new Dimension(650, 350));
         JOptionPane.showMessageDialog(PicviewMainwin.this, sp);
      }
   };

   private Action showImageList = new AbstractAction("Show Image List") {
      @Override
      public void actionPerformed(ActionEvent e) {
         JOptionPane.showMessageDialog(PicviewMainwin.this, new ImageListDisplay(threader));
      }
   };

   private Action freeScaling = new AbstractAction("Free scaling") {
      @Override
      public void actionPerformed(ActionEvent e) {
         String r = JOptionPane.showInputDialog(PicviewMainwin.this, "Enter percentile scale", Integer.valueOf(100));
         if(r != null) {
            int p = Integer.parseInt(r);
            imgComp.scaleToPercent(p);
         }
      }
   };

   private Action showMeta = new AbstractAction("Show image metadata") {
      @Override
      public void actionPerformed(ActionEvent e) {
         JTextArea ta = new JTextArea(imgComp.currIm.getMeta());
         JScrollPane sp = new JScrollPane(ta);
         sp.setMaximumSize(new Dimension(800, 600));
         sp.setPreferredSize(new Dimension(800, 600));
         JOptionPane.showMessageDialog(PicviewMainwin.this, sp, "Image Metadata", JOptionPane.INFORMATION_MESSAGE);
      }
   };

   private Action exitAction = new AbstractAction("Exit") {
      @Override
      public void actionPerformed(ActionEvent e) {
         System.exit(0);
      }
   };

   private void setInitialSize(PrefsBean pb) {
      Toolkit tk = Toolkit.getDefaultToolkit();
      Dimension screenSize = tk.getScreenSize();
      Insets si = tk.getScreenInsets(getGraphicsConfiguration());
      Insets vi = new Insets(pb.isIgnTop() ? 0 : si.top, pb.isIgnLeft() ? 0 : si.left, pb.isIgnBottom() ? 0 : si.bottom, pb.isIgnRight() ? 0 : si.right);

      setBounds(vi.left, vi.top, screenSize.width - vi.left - vi.right, screenSize.height - vi.top - vi.bottom);
      if(pb.isMaxOnStartup())
         setExtendedState(JFrame.MAXIMIZED_BOTH);
   }

   private Action showCheatSheetAction = new AbstractAction("Show Key Bindings") {
      @Override
      public void actionPerformed(ActionEvent e) {
         JPanel p = new JPanel(new BorderLayout());
         p.add(new JLabel(cheatSheet), BorderLayout.CENTER);
         JPanel bbox = new JPanel(new FlowLayout(FlowLayout.CENTER));
         JButton btn = new JButton("OK");
         bbox.add(btn);
         p.add(bbox, BorderLayout.SOUTH);
         p.validate();
         Dimension pps = p.getPreferredSize();
         Dimension d = getSize();
         final Popup pop = PopupFactory.getSharedInstance().getPopup(PicviewMainwin.this, p, d.width - pps.width, d.height - pps.height);
         btn.setAction(new AbstractAction("OK") {
            @Override
            public void actionPerformed(ActionEvent e) {
               pop.hide();
            }
         });
         pop.show();
         //JOptionPane.showMessageDialog(PicviewMainwin.this, new JLabel(cheatSheet));
      }
   };

   private static final String cheatSheet
      = "<html>\n"
      + "<body>\n"
      + "<table border=1>\n"
      + "<tr><th>Key</th><th>Function</th></tr>\n"
      + "<tr><td>&larr; &rarr; &uarr; &darr;</td><td>Scroll (slower with SHIFT)</td></tr>\n"
      + "<tr><td>SPACE</td><td>Next picture</td></tr>\n"
      + "<tr><td>BACKSPACE</td><td>Previous picture</td></tr>\n"
      + "<tr><td>n</td><td>Scale to normal size / reset picture</td></tr>\n"
      + "<tr><td>d</td><td>Scale to double size</td></tr>\n"
      + "<tr><td>h</td><td>Scale to half size</td></tr>\n"
      + "<tr><td>f</td><td>Scale to fit window</td></tr>\n"
      + "<tr><td>F</td><td>Toggle automatic scale to fit window</td></tr>\n"
      + "<tr><td>W</td><td>Scale to fit window witdh</td></tr>\n"
      + "<tr><td>H</td><td>Scale to fit window height</td></tr>\n"
      + "<tr><td>s</td><td>Smooth filter</td></tr>\n"
      + "<tr><td>S</td><td>Sharpen filter</td></tr>\n"
      + "<tr><td>g</td><td>Convert to grayscale</td></tr>\n"
      + "<tr><td>+</td><td>Increase zoom level</td></tr>\n"
      + "<tr><td>-</td><td>Decrease zoom level</td></tr>\n"
      + "<tr><td>p</td><td>Flip horizontally</td></tr>\n"
      + "<tr><td>P</td><td>Flip vertically</td></tr>\n"
      + "<tr><td>r</td><td>Rotate 90° clockwise</td></tr>\n"
      + "<tr><td>R</td><td>Rotate 90° counterclockwise</td></tr>\n"
      + "<tr><td>q</td><td>Exit</td></tr>\n"
      + "</table>\n"
      + "</body>\n"
      + "</html>";

   private Action toggleFullScreenAction = new AbstractAction("Toggle full screen") {
      @Override
      public void actionPerformed(ActionEvent e) {
         // kk... das Fenster an sich kann man nicht nachträglich ändern,
         // insbesondere kein "setUndecorated" oder ähnliches. D.h., das Ganze
         // müßte so refactored werden, daß der gesamte Inhalt und die gesamte
         // Steuerung in eine separate Komponente gehen, und diese sich
         // dynamisch andere Eltern-Komponenten erstellt und dazwischen wechselt

         GraphicsEnvironment env = GraphicsEnvironment.getLocalGraphicsEnvironment();
         GraphicsDevice device = env.getDefaultScreenDevice();

         //setUndecorated(true);
         //setIgnoreRepaint(true);
         device.setFullScreenWindow(PicviewMainwin.this);
      }
   };

   private KeyListener keyListener = new KeyAdapter() {
      @Override
      public void keyTyped(KeyEvent e) {
         switch(e.getKeyChar()) {
         case 'q':
            System.exit(0);
            break;
         case 'd':
            imgComp.scaleToPercent(200);
            break;
         case 'n':
            imgComp.scaleToPercent(100);
            break;
         case 'h':
            imgComp.scaleToPercent(50);
            break;
         case 'f':
            imgComp.scaleToFit(ScaleToFitAxis.BOTH);
            break;
         case 'F':
            autofit = !autofit;
            if(autofit)
               imgComp.scaleToFitDownOnly();
            else
               imgComp.scaleToPercent(100);
            updateImageInfo();
            break;
         case 'W':
            imgComp.scaleToFit(ScaleToFitAxis.WIDTH);
            break;
         case 'H':
            imgComp.scaleToFit(ScaleToFitAxis.HEIGHT);
            break;
         case 's':
            imgComp.smooth();
            break;
         case 'S':
            imgComp.sharpen();
            break;
         case 'g':
            imgComp.convertToGrayscale();
            break;
         case '+':
            imgComp.scaleUp();
            break;
         case '-':
            imgComp.scaleDown();
            break;
         case 'p':
            imgComp.flip(FlipAxis.HORIZONTAL);
            break;
         case 'P':
            imgComp.flip(FlipAxis.VERTICAL);
            break;
         case 'c':
            imgComp.adjustContrast(0.1f, 0.0f);
            break;
         case 'C':
            imgComp.adjustContrast(-0.1f, 0.0f);
            break;
         case 'b':
            imgComp.adjustContrast(0.0f, 5.0f);
            break;
         case 'B':
            imgComp.adjustContrast(0.f, -5.0f);
            break;
         case 'r':
            imgComp.rotate(90);
            break;
         case 'R':
            imgComp.rotate(-90);
            break;
         case 't': {
            if(thumbnailCmp != null) {
               getContentPane().remove(thumbnailCmp);
               getContentPane().add(imgComp, MouseBasedLayout.MAIN);
               imgComp.validate();
               thumbnailCmp = null;
               repaint();
            }
            else {
               thumbnailCmp = new ThumbnailCmp(PicviewMainwin.this, threader, imgComp.getSize());
               getContentPane().remove(imgComp);
               getContentPane().add(thumbnailCmp, MouseBasedLayout.MAIN);
               thumbnailCmp.validate();
               thumbnailCmp.addKeyListener(this);
            }
            validate();
         }

         default:
            break;
         }
      }

      @Override
      public void keyPressed(KeyEvent e) {
         switch(e.getKeyCode()) {
         case KeyEvent.VK_SPACE:
            nextImage(1);
            break;
         case KeyEvent.VK_BACK_SPACE:
            nextImage(-1);
            break;
         case KeyEvent.VK_UP:
            imgComp.scroll(0, e.isShiftDown() ? 10 : 100);
            break;
         case KeyEvent.VK_DOWN:
            imgComp.scroll(0, e.isShiftDown() ? -10 : -100);
            break;
         case KeyEvent.VK_LEFT:
            imgComp.scroll(e.isShiftDown() ? 10 : 100, 0);
            break;
         case KeyEvent.VK_RIGHT:
            imgComp.scroll(e.isShiftDown() ? -10 : -100, 0);
            break;
         }
      }
   };

   /**
    * simple drop target which calles openImage on all dropped files
    */
   private DropTargetAdapter dropTargetAdapter = new DropTargetAdapter() {
      @Override
      public void drop(DropTargetDropEvent dtde) {
         Transferable trn = dtde.getTransferable();
         if(trn.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
            try {
               dtde.acceptDrop(DnDConstants.ACTION_COPY);
               @SuppressWarnings("unchecked")
               List<File> data = (List<File>) trn.getTransferData(DataFlavor.javaFileListFlavor);
               List<Path> asPaths = data.stream().map(File::toPath).collect(Collectors.toList());
               JJPv.addNewBatchFromPaths(asPaths);
            }
            catch(UnsupportedFlavorException | IOException e) {
               throw new RuntimeException(e);
            }
         }
      }
   };

   public void nextImage(final int off) {
      int n = threader.getImageCount();
      int newFnIndex = (fnIndex + off + n) % n;
      ImgStruct im = threader.getImageAt(newFnIndex);
      if(im.getStatus() == Status.READY) {
         imgComp.setImage(im);
         if(autofit)
            imgComp.scaleToFitDownOnly();
         fnIndex = newFnIndex;
         threader.setCurrentIndex(newFnIndex);
         updateImageInfo();
         validate();
      }
      else if(im.getStatus() == Status.ERROR) {
         fnIndex = newFnIndex;
         nextImage(off);
      }
      else {
         SwingUtilities.invokeLater(new Runnable() {
            @Override
            public void run() {
               //System.out.println("Retry for " + fnIndex + " + " + off);
               try {
                  Thread.sleep(250);
               }
               catch(InterruptedException e) {
                  throw new RuntimeException(e);
               }
               nextImage(off);
            }
         });
      }
   }

   private void updateImageInfo() {
      if(imgComp != null && imgComp.currIm != null)
         setTitle(String.format("JJPv %s:: %d / %d (%d x %d) @%d%% %s [%d] %s",
            JJPv.VERSION,
            fnIndex + 1,
            threader.getImageCount(),
            imgComp.currIm.getOrigDimension().width,
            imgComp.currIm.getOrigDimension().height,
            imgComp.scalePercentage,
            imgComp.currIm.getOrigLocation(),
            imgComp.currIm.getBatchNumber(),
            (autofit ? "[F]" : "")
            ));
      else
         setTitle(String.format("JJPv %s", JJPv.VERSION));
   }

   private class ImgCmp extends JComponent {
      private ImgStruct  currIm;
      private Image      image;
      private Dimension  scaleDim;      // scaled dimension == curr display size
      private int        scalePercentage;
      private float      contrastScale;
      private float      brightnessOffset;
      private Point      drawOffset;

      public ImgCmp() {
         drawOffset = new Point();
         addComponentListener(new ComponentAdapter() {
            @Override
            public void componentShown(ComponentEvent e) {
               setBaseDrawOffset();
            }

            @Override
            public void componentResized(ComponentEvent e) {
               setBaseDrawOffset();
            }
         });
      }

      /**
       * Percentile scaling and base method for all other scaling operations
       *
       * @param percentage
       */
      public void scaleToPercent(int percentage) {
         if(currIm == null)
            return;

         scaleDim = new Dimension(currIm.getOrigDimension().width * percentage / 100, currIm.getOrigDimension().height * percentage / 100);
         image = currIm.getImage().getScaledInstance(scaleDim.width, scaleDim.height, Image.SCALE_AREA_AVERAGING);
         this.scalePercentage = percentage;
         this.contrastScale = 1.0f;
         this.brightnessOffset = 0.0f;
         updateImageInfo();
         setBaseDrawOffset();
      }

      public void scaleToFit(ScaleToFitAxis axis) {
         if(currIm == null)
            return;

         Dimension d = getSize();
         Dimension o = currIm.getOrigDimension();
         double fw = (double) d.width / (double) o.width;
         double fh = (double) d.height / (double) o.height;
         scaleToPercent((int) (axis.combine(fw, fh) * 100));
      }

      public void scaleUp() {
         Integer np = CollectionUtil.firstElement(CollectionUtil.iterableArray(scaleDims),
            new Filter<Integer>() {
               @Override
               public boolean matches(Integer t) {
                  return t > scalePercentage;
               }});
         if(np != null)
            scaleToPercent(np);
      }

      public void scaleDown() {
         ArrayList<Integer> revArr = CollectionUtil.addAll(new ArrayList<Integer>(), scaleDims);
         Collections.reverse(revArr);
         Integer np = CollectionUtil.firstElement(revArr,
            new Filter<Integer>() {
               @Override
               public boolean matches(Integer t) {
                  return t < scalePercentage;
               }});
         if(np != null)
            scaleToPercent(np);
      }

      public void scaleToFitDownOnly() {
         if(currIm == null)
            return;

         Dimension d = getSize();
         Dimension o = currIm.getOrigDimension();
         double fw = (double) d.width / (double) o.width;
         double fh = (double) d.height / (double) o.height;
         int percentage = (int) (ScaleToFitAxis.BOTH.combine(fw, fh) * 100);
         if(percentage < 100)
            scaleToPercent(percentage);
      }

      public void scroll(int xoff, int yoff) {
         if(currIm == null)
            return;
         Dimension d = getSize();
         if(xoff != 0) {
            if(scaleDim.width > d.width) {
               drawOffset.x += xoff;
               if(drawOffset.x > 0)
                  drawOffset.x = 0;
               if(drawOffset.x + scaleDim.width < d.width)
                  drawOffset.x = d.width - scaleDim.width;
               repaint();
            }
         }
         if(yoff != 0) {
            if(scaleDim.height > d.height) {
               drawOffset.y += yoff;
               if(drawOffset.y > 0)
                  drawOffset.y = 0;
               if(drawOffset.y + scaleDim.height < d.height)
                  drawOffset.y = d.height - scaleDim.height;
               repaint();
            }
         }
      }

      public void smooth() {
         float oneNinth = 1f / 9f;
         Kernel kernel = new Kernel(3, 3, new float[] {
            oneNinth, oneNinth, oneNinth,
            oneNinth, oneNinth, oneNinth,
            oneNinth, oneNinth, oneNinth });
         convolve(kernel);
      }

      public void sharpen() {
         float cbase = -0.5f;
         Kernel kernel = new Kernel(3, 3, new float[] {
            cbase, cbase, cbase,
            cbase, -8 * cbase + 1, cbase,
            cbase, cbase, cbase });
         convolve(kernel);
      }

      public void rotate(int degrees) {
         double angleRad = Math.toRadians(degrees);

         AffineTransform tx = new AffineTransform();
         // last, width = height and height = width :)
         tx.translate(scaleDim.height / 2, scaleDim.width / 2);
         tx.rotate(angleRad);
         // first - center image at the origin so rotate works OK
         tx.translate(-scaleDim.width / 2, -scaleDim.height / 2);

         AffineTransformOp op = new AffineTransformOp(tx, AffineTransformOp.TYPE_BILINEAR);

         // new destination image where height = width and width = height.
         Pair<BufferedImage, BufferedImage> sd = getSourceAndDestinationImagesForOperation(op);
         op.filter(sd.x, sd.y);

         scaleDim = new Dimension(sd.y.getWidth(), sd.y.getHeight());
         image = sd.y;
         updateImageInfo();
         setBaseDrawOffset();
      }

      private Pair<BufferedImage, BufferedImage> getSourceAndDestinationImagesForOperation(BufferedImageOp op) {
         BufferedImage dst, src;
         if(image instanceof BufferedImage) {
            src = (BufferedImage) image;
            dst = op.createCompatibleDestImage(src, ColorModel.getRGBdefault());
         }
         else {
            src = new BufferedImage(scaleDim.width, scaleDim.height, BufferedImage.TYPE_INT_ARGB);
            src.getGraphics().drawImage(image, 0, 0, this);
            dst = op.createCompatibleDestImage(src, ColorModel.getRGBdefault());
         }
         return new Pair<BufferedImage, BufferedImage>(src, dst);
      }

      /**
       * Apply a convolution matrix
       *
       * @param kernel the matrix
       */
      private void convolve(Kernel kernel) {
         if(currIm == null)
            return;

         BufferedImageOp op = new ConvolveOp(kernel);
         Pair<BufferedImage, BufferedImage> sd = getSourceAndDestinationImagesForOperation(op);
         op.filter(sd.x, sd.y);
         image = sd.y;
         repaint();
      }

      private void convertToGrayscale() {
         BufferedImageOp op = new ColorConvertOp(ColorSpace.getInstance(ColorSpace.CS_GRAY), null);
         Pair<BufferedImage, BufferedImage> sd = getSourceAndDestinationImagesForOperation(op);
         image = op.filter(sd.x, sd.y);
         repaint();
      }

      private void flip(FlipAxis axis) {
         BufferedImageOp op = axis.getTransform(image);
         Pair<BufferedImage, BufferedImage> sd = getSourceAndDestinationImagesForOperation(op);
         op.filter(sd.x, sd.y);
         image = sd.y;
         repaint();
      }

      public void adjustContrast(float c, float b) {
         contrastScale += c;
         if(contrastScale < 0f)
            contrastScale = 0f;
         else if(contrastScale > 2.0f)
            contrastScale = 2.0f;

         brightnessOffset += b;

         BufferedImageOp op = new RescaleOp(
            new float[] { contrastScale, contrastScale, contrastScale, 1.0f },
            new float[] { brightnessOffset, brightnessOffset, brightnessOffset, 0.0f },
            null);
         Pair<BufferedImage, BufferedImage> sd = getSourceAndDestinationImagesForOperation(op);
         op.filter(sd.x, sd.y);
         image = sd.y;
         repaint();
      }


      public synchronized void setImage(ImgStruct ims) {
         this.currIm = ims;
         this.image = ims.getImage();
         this.scaleDim = new Dimension(ims.getOrigDimension());
         this.scalePercentage = 100;
         this.contrastScale = 1.0f;
         this.brightnessOffset = 0.0f;

         updateImageInfo();
         setBaseDrawOffset();
      }

      private void setBaseDrawOffset() {
         if(currIm != null) {
            Dimension d = getSize();
            drawOffset.x = (scaleDim.width < d.width) ? ((d.width - scaleDim.width) / 2) : 0;
            drawOffset.y = (scaleDim.height < d.height) ? ((d.height - scaleDim.height) / 2) : 0;
            repaint();
         }
      }

      @Override
      protected void paintComponent(Graphics g) {
         Dimension d = getSize();
         Color bg = Color.BLACK;
         g.setColor(bg);

         if(image != null) {
            if(scaleDim.width >= d.width && scaleDim.height >= d.height) {
               Rectangle clip = g.getClipBounds();
               if(clip == null)
                  clip = new Rectangle(d);
               g.fillRect(clip.x, clip.y, clip.width, clip.height);
               g.drawImage(image,
                  clip.x, clip.y, clip.x + clip.width, clip.y + clip.height,
                  clip.x - drawOffset.x, clip.y - drawOffset.y, clip.x - drawOffset.x + clip.width, clip.y - drawOffset.y + clip.height, bg, this);
            }
            else {
               g.fillRect(0, 0, d.width, d.height);
               g.drawImage(image, drawOffset.x, drawOffset.y, bg, this);
            }
         }
         else {
            g.fillRect(0, 0, d.width, d.height);
         }
      }

      @Override
      public boolean imageUpdate(Image img, int infoflags, int x, int y, int w, int h) {
         if(img == image && (infoflags & ImageObserver.FRAMEBITS) != 0)
            repaint();
         return super.imageUpdate(img, infoflags, x, y, w, h);
      }
   }
}


