package priv.mtj.jjpv;

import java.util.prefs.Preferences;

import org.colllibui.beanmeta.BeanProperty;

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

   @BeanProperty(index = 1, label = "Maximize on startup")
   public boolean isMaxOnStartup() {
      return maxOnStartup;
   }

   public void setMaxOnStartup(boolean maxOnStartup) {
      this.maxOnStartup = maxOnStartup;
   }

   @BeanProperty(index = 2, label = "Ignore top screen insets")
   public boolean isIgnTop() {
      return ignTop;
   }

   public void setIgnTop(boolean ignTop) {
      this.ignTop = ignTop;
   }

   @BeanProperty(index = 3, label = "Ignore bottom screen insets")
   public boolean isIgnBottom() {
      return ignBottom;
   }

   public void setIgnBottom(boolean ignBottom) {
      this.ignBottom = ignBottom;
   }

   @BeanProperty(index = 4, label = "Ignore left screen insets")
   public boolean isIgnLeft() {
      return ignLeft;
   }

   public void setIgnLeft(boolean ignLeft) {
      this.ignLeft = ignLeft;
   }

   @BeanProperty(index = 5, label = "Ignore right screen insets")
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
