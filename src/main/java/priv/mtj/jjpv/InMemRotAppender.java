package priv.mtj.jjpv;

import java.util.LinkedList;
import java.util.stream.Collectors;

import org.apache.logging.log4j.core.Filter;
import org.apache.logging.log4j.core.Layout;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.plugins.Plugin;
import org.apache.logging.log4j.core.config.plugins.PluginAttribute;
import org.apache.logging.log4j.core.config.plugins.PluginElement;
import org.apache.logging.log4j.core.config.plugins.PluginFactory;
import org.apache.logging.log4j.core.impl.ThrowableProxy;

@Plugin(name = "InMemRotAppender", category = "Core", elementType = "appender", printObject = true)
public class InMemRotAppender extends AbstractAppender {
   public static final InMemRotAppender INSTANCE = new InMemRotAppender();

   private LinkedList<LogEvent> content = new LinkedList<LogEvent>();

   private InMemRotAppender() {
      super("InMemRotAppender", null, null);
   }

   @PluginFactory
   public static InMemRotAppender createAppender(
         @PluginAttribute("name") String name,
         @PluginAttribute("ignoreExceptions") boolean ignoreExceptions,
         @PluginElement("Layout") Layout<?> layout,
         @PluginElement("Filters") Filter filter) {
      return InMemRotAppender.INSTANCE;
   }

   public String asString() {
      return content.stream()
            .map(e -> {
               ThrowableProxy tp = e.getThrownProxy();
               if (tp != null)
                  return String.format("[%s] %s\n%s", e.getLevel().toString(), e.getMessage().getFormattedMessage(),
                        tp.getExtendedStackTraceAsString());
               return String.format("[%s] %s", e.getLevel().toString(), e.getMessage().getFormattedMessage());
            })
            .collect(Collectors.joining("\n"));
   }

   @Override
   public void append(LogEvent event) {
      if (content.size() >= 1000)
         content.remove(0);
      content.add(event);
   }
}
