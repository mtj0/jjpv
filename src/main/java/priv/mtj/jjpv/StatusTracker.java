package priv.mtj.jjpv;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Taskbar;
import java.awt.Taskbar.Feature;
import java.awt.Taskbar.State;

import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JSlider;

public class StatusTracker extends JPanel implements ImageThreader.ThreaderUpdateListener {
   private ImageThreader threader;
   private JFrame        containerFrame;
   private JProgressBar  downloadStatus;
   private JSlider       posSlide;

   public StatusTracker(ImageThreader threader, JFrame containerFrame) {
      this.threader = threader;
      this.containerFrame = containerFrame;
      setLayout(new FlowLayout());
      setPreferredSize(new Dimension(Short.MAX_VALUE, 24));
      setBackground(Color.WHITE);

      downloadStatus = new JProgressBar(JProgressBar.HORIZONTAL);
      downloadStatus.setStringPainted(true);
      downloadStatus.setToolTipText("Download Status");
      add(downloadStatus);

      posSlide = new JSlider(JSlider.HORIZONTAL);
      posSlide.setEnabled(false);
      posSlide.setMinorTickSpacing(1);
      posSlide.setMajorTickSpacing(10);
      posSlide.setPaintTicks(true);
      add(posSlide);

      updateStatus();
      threader.addThreaderUpdateListener(this);

      validate();
   }

   private void updateStatus() {
      int cnt = threader.getImageCount();
      int dl = threader.getDownloadedImageCount();
      updateDownloadStatus(cnt, dl);
      updateTaskbar(cnt, dl);
      updatePositionSlider(cnt);
   }

   private void updateDownloadStatus(int cnt, int dl) {
      downloadStatus.setMaximum(cnt);
      downloadStatus.setValue(dl);
      downloadStatus.setString(String.format("%d / %d", dl, cnt));
   }

   private void updateTaskbar(int max, int curr) {
      if(Taskbar.isTaskbarSupported()) {
         Taskbar taskbar = Taskbar.getTaskbar();
         if(taskbar.isSupported(Feature.PROGRESS_STATE_WINDOW)) {
            if(curr < max) {
               taskbar.setWindowProgressState(containerFrame, State.NORMAL);
               taskbar.setWindowProgressValue(containerFrame, curr * 100 / max);
            }
            else {
               taskbar.setWindowProgressState(containerFrame, State.OFF);
            }
         }
      }
   }

   private void updatePositionSlider(int cnt) {
      posSlide.setMinimum(0);
      posSlide.setMaximum(cnt);
      posSlide.setValue(threader.getCurrentIndex());
   }

   @Override
   public void threaderUpdates() {
      updateStatus();
   }
}
