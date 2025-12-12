package priv.mtj.jjpv;

import java.awt.BorderLayout;

import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.table.AbstractTableModel;

public class ImageListDisplay extends JPanel {
   public ImageListDisplay(ImageThreader threader) {
      setLayout(new BorderLayout());
      JTable table = new JTable(new ImageDisplayModel(threader));
      table.getColumnModel().getColumn(0).setPreferredWidth(500);
      table.getColumnModel().getColumn(1).setPreferredWidth(80);
      add(new JScrollPane(table), BorderLayout.CENTER);
   }
   
   private static class ImageDisplayModel extends AbstractTableModel {
      private ImageThreader threader;

      public ImageDisplayModel(ImageThreader threader) {
         this.threader = threader;
      }

      @Override
      public int getRowCount() {
         return threader.getImageCount();
      }

      @Override
      public int getColumnCount() {
         return 2;
      }

      
      @Override
      public String getColumnName(int column) {
         String[] cols = { "Image", "Status" };
         return cols[column];
      }

      @Override
      public boolean isCellEditable(int rowIndex, int columnIndex) {
         return false;
      }

      @Override
      public Object getValueAt(int rowIndex, int columnIndex) {
         ImgStruct img = threader.getImageAt(rowIndex);
         if(columnIndex == 0)
            return img.getOrigLocation();
         else
            return img.getStatus().toString();
      }
   }
}
