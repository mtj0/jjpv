package priv.mtj.jjpv;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.LinkedHashMap;
import java.util.Map;

import javax.swing.JComponent;

import org.colllib.datastruct.Pair;

@SuppressWarnings("unused")
public class ThumbnailCmp extends JComponent {
   private static final int TNAILS_PER_ROW = 8;
   private static final int SPACE_BETWEEN = 20;
   
   private PicviewMainwin                                          parent;
   private ImageThreader                                           threader;
   private Dimension                                               size;

   private BufferedImage                                           buffer;
   private int                                                     tnailSize;
   private Map<ImgStruct, Pair<Pair<Integer, Integer>, Rectangle>> imgInfo;
   
   public ThumbnailCmp(PicviewMainwin parent, ImageThreader threader,
      Dimension size) {
      this.parent = parent;
      this.threader = threader;
      this.size = size;
      buffer = new BufferedImage(size.width, size.height, BufferedImage.TYPE_INT_ARGB);
      
      tnailSize = (size.width - (TNAILS_PER_ROW + 1) * SPACE_BETWEEN) / TNAILS_PER_ROW;
      imgInfo = new LinkedHashMap<>();
      
      for(int i = 0, n = threader.getImageCount(); i < n; i++) {
         ImgStruct im = threader.getImageAt(i);
         int x = i % TNAILS_PER_ROW;
         int y = i / TNAILS_PER_ROW;
         Dimension imDim = im.getOrigDimension();
         Rectangle r = new Rectangle(x * tnailSize + SPACE_BETWEEN * (x + 1), y * tnailSize + SPACE_BETWEEN * (y + 1), -1, -1);
         if(imDim != null && imDim.width > 0 && imDim.height > 0) {
            double fw = (double) tnailSize / (double) imDim.width;
            double fh = (double) tnailSize / (double) imDim.height;
            double f = Math.min(fw, fh);
            int nw = (int) (imDim.width * f);
            int nh = (int) (imDim.height * f);
            int offX = nw < tnailSize ? ((tnailSize - nw) / 2) : 0;
            int offY = nh < tnailSize ? ((tnailSize - nh) / 2) : 0;
            r.x += offX;
            r.y += offY;
            r.width = nw;
            r.height = nh;
         }
         imgInfo.put(im, new Pair<>(new Pair<>(x, y), r));
      }
   }
   
   @Override
   protected void paintComponent(Graphics g) {
      Dimension d = getSize();
      Color bg = Color.BLACK;
      g.setColor(bg);
      g.fillRect(0, 0, d.width, d.height);

      for(ImgStruct im : imgInfo.keySet()) {
         Pair<Pair<Integer, Integer>, Rectangle> v = imgInfo.get(im);
         Rectangle r = v.y;
         if(r.width > 0 && r.height > 0) {
            Dimension od = im.getOrigDimension();
            g.drawImage(im.getImage(), r.x, r.y, r.x + r.width, r.y + r.height, 0, 0, od.width, od.height, this);
         }
         else {
            g.setColor(Color.WHITE);
            g.drawRect(r.x, r.y, tnailSize, tnailSize);
         }
      }
   }
}
