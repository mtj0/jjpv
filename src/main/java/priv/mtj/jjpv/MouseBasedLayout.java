package priv.mtj.jjpv;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.LayoutManager2;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;

/**
 * Special layout for the main window, which only makes the status bar visible
 * when the mouse is in the lower 20 px of the window.
 */
public class MouseBasedLayout implements LayoutManager2 {
   public static final String MAIN = "main";
   public static final String BORDER = "border";
   
   private final Container parent;
   
   private Component mainComp;
   private Component borderComp;

   private boolean   mouseInHotArea = false;
   
   public MouseBasedLayout(Container parent) {
      this.parent = parent;
      this.parent.addMouseMotionListener(new MouseMotionAdapter() {
         @Override
         public void mouseMoved(MouseEvent e) {
            Dimension d = MouseBasedLayout.this.parent.getSize();
            int y = e.getY();
            boolean newHot = y >= d.height - 20;
            if(newHot != mouseInHotArea) {
               mouseInHotArea = newHot;
               layoutContainer(MouseBasedLayout.this.parent);
            }
         }
      });
   }

   @Override
   public void addLayoutComponent(String name, Component comp) {
      switch(name) {
      case MAIN:
         mainComp = comp;
         break;
      case BORDER:
         borderComp = comp;
         break;
      default:
         throw new IllegalArgumentException();
      }
   }

   @Override
   public void addLayoutComponent(Component comp, Object constraints) {
      if(constraints instanceof String)
         addLayoutComponent((String) constraints, comp);
      else
         throw new IllegalArgumentException();
   }

   @Override
   public void removeLayoutComponent(Component comp) {
      if(mainComp == comp)
         mainComp = null;
      else if(borderComp == comp)
         borderComp = null;
   }

   @Override
   public Dimension preferredLayoutSize(Container parent) {
      if(parent != this.parent)
         throw new IllegalArgumentException();
      return parent.getPreferredSize();
   }

   @Override
   public Dimension minimumLayoutSize(Container parent) {
      if(parent != this.parent)
         throw new IllegalArgumentException();
      return parent.getMinimumSize();
   }

   @Override
   public Dimension maximumLayoutSize(Container parent) {
      if(parent != this.parent)
         throw new IllegalArgumentException();
      return parent.getMaximumSize();
   }


   @Override
   public void layoutContainer(Container parent) {
      if(parent != this.parent)
         throw new IllegalArgumentException();

      Dimension d = parent.getSize();
      if(mainComp != null) {
         mainComp.setBounds(0, 0, d.width, d.height);
         mainComp.validate();
      }
      if(borderComp != null) {
         Dimension bd = borderComp.getPreferredSize();
         if(mouseInHotArea)
            borderComp.setBounds(0, d.height - bd.height, d.width, bd.height);
         else
            borderComp.setBounds(0, d.height, d.width, 0);
         borderComp.validate();
      }
   }

   @Override
   public float getLayoutAlignmentX(Container parent) {
      if(parent != this.parent)
         throw new IllegalArgumentException();
      return 0;
   }

   @Override
   public float getLayoutAlignmentY(Container parent) {
      if(parent != this.parent)
         throw new IllegalArgumentException();
      return 0;
   }

   @Override
   public void invalidateLayout(Container parent) {
      if(parent != this.parent)
         throw new IllegalArgumentException();
   }
}
