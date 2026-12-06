package de.xurosmp.stafflogin;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.Marker;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.filter.AbstractFilter;
import org.apache.logging.log4j.message.Message;

import java.util.Locale;

/** Unterdrueckt Konsolenzeilen wie "X issued server command: /login geheim". */
final class LogFilter extends AbstractFilter {
    private static final String[] CMDS = {"/login ", "/l ", "/register ", "/reg ", "/changepassword ", "/cpw ", "/stafflogin:login ", "/stafflogin:register "};

    static LogFilter install() {
        LogFilter f = new LogFilter();
        ((Logger) org.apache.logging.log4j.LogManager.getRootLogger()).addFilter(f);
        return f;
    }

    private static boolean hide(String m) {
        if (m == null) return false;
        String s = m.toLowerCase(Locale.ROOT);
        int i = s.indexOf("issued server command:");
        if (i < 0) return false;
        String rest = s.substring(i + "issued server command:".length()).trim() + " ";
        for (String c : CMDS) if (rest.startsWith(c)) return true;
        return false;
    }

    @Override public Result filter(LogEvent e) {
        return e != null && e.getMessage() != null && hide(e.getMessage().getFormattedMessage()) ? Result.DENY : Result.NEUTRAL;
    }
    @Override public Result filter(Logger l, Level lv, Marker m, Message msg, Throwable t) {
        return msg != null && hide(msg.getFormattedMessage()) ? Result.DENY : Result.NEUTRAL;
    }
    @Override public Result filter(Logger l, Level lv, Marker m, String msg, Object... p) { return hide(msg) ? Result.DENY : Result.NEUTRAL; }
    @Override public Result filter(Logger l, Level lv, Marker m, Object msg, Throwable t) { return msg != null && hide(msg.toString()) ? Result.DENY : Result.NEUTRAL; }
}
