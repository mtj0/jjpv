package priv.mtj.jjpv;

import java.util.prefs.Preferences;

public class PrefsBean {
   private boolean maxOnStartup = false;
   private boolean ignTop = false;
   private boolean ignBottom = false;
   private boolean ignLeft = false;
   private boolean ignRight = false;

   public PrefsBean() {
   }

   public PrefsBean(boolean maxOnStartup, boolean ignTop, boolean ignBottom, boolean ignLeft, boolean ignRight) {
      this.maxOnStartup = maxOnStartup;
      this.ignTop = ignTop;
      this.ignBottom = ignBottom;
      this.ignLeft = ignLeft;
      this.ignRight = ignRight;
   }

   public boolean isMaxOnStartup() {
      return maxOnStartup;
   }

   public void setMaxOnStartup(boolean maxOnStartup) {
      this.maxOnStartup = maxOnStartup;
   }

   public boolean isIgnTop() {
      return ignTop;
   }

   public void setIgnTop(boolean ignTop) {
      this.ignTop = ignTop;
   }

   public boolean isIgnBottom() {
      return ignBottom;
   }

   public void setIgnBottom(boolean ignBottom) {
      this.ignBottom = ignBottom;
   }

   public boolean isIgnLeft() {
      return ignLeft;
   }

   public void setIgnLeft(boolean ignLeft) {
      this.ignLeft = ignLeft;
   }

   public boolean isIgnRight() {
      return ignRight;
   }

   public void setIgnRight(boolean ignRight) {
      this.ignRight = ignRight;
   }

   public static PrefsBean fromPrefs(Preferences pnode) {
      PrefsBean pb = new PrefsBean();
      pb.maxOnStartup = pnode.getBoolean("PrefsBean.maxOnStartup", false);
      pb.ignTop = pnode.getBoolean("PrefsBean.ignTop", false);
      pb.ignBottom = pnode.getBoolean("PrefsBean.ignBottom", false);
      pb.ignLeft = pnode.getBoolean("PrefsBean.ignLeft", false);
      pb.ignRight = pnode.getBoolean("PrefsBean.ignRight", false);
      return pb;
   }

   public static void toPrefs(PrefsBean bean, Preferences pnode) {
      pnode.putBoolean("PrefsBean.maxOnStartup", bean.maxOnStartup);
      pnode.putBoolean("PrefsBean.ignTop", bean.ignTop);
      pnode.putBoolean("PrefsBean.ignBottom", bean.ignBottom);
      pnode.putBoolean("PrefsBean.ignLeft", bean.ignLeft);
      pnode.putBoolean("PrefsBean.ignRight", bean.ignRight);
   }
}
