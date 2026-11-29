package org.s5100.home;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** File operations for the file manager. Runs on a worker thread. */
public final class FileOps {
    private FileOps() {}

    /** Clipboard shared by all file pages. */
    public static final ArrayList<File> clip = new ArrayList<File>();
    public static boolean clipMove;

    public interface Progress { void update(String what); boolean cancelled(); }

    public static String size(long b) {
        if (b < 1024) return b + " B";
        return Sys.size(b);
    }

    public static long totalSize(File f) {
        if (f.isFile()) return f.length();
        long s = 0;
        File[] k = f.listFiles();
        if (k != null) for (File c : k) s += totalSize(c);
        return s;
    }

    /** Name for a copy target that does not exist yet ("name (2).ext"). */
    public static File freeName(File dir, String name) {
        File t = new File(dir, name);
        if (!t.exists()) return t;
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        String ext = dot > 0 ? name.substring(dot) : "";
        for (int i = 2; ; i++) {
            t = new File(dir, base + " (" + i + ")" + ext);
            if (!t.exists()) return t;
        }
    }

    public static void copy(File src, File dst, Progress p) throws Exception {
        if (p.cancelled()) throw new Exception("Abgebrochen");
        if (src.isDirectory()) {
            if (isInside(dst, src)) throw new Exception("Ordner kann nicht in sich selbst kopiert werden");
            if (!dst.mkdirs() && !dst.isDirectory()) throw new Exception("Ordner nicht anlegbar: " + dst.getName());
            File[] k = src.listFiles();
            if (k != null) for (File c : k) copy(c, new File(dst, c.getName()), p);
            return;
        }
        p.update(src.getName());
        InputStream in = new FileInputStream(src);
        OutputStream out = new FileOutputStream(dst);
        try {
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) {
                if (p.cancelled()) throw new Exception("Abgebrochen");
                out.write(buf, 0, n);
            }
        } finally {
            in.close();
            out.close();
        }
        dst.setLastModified(src.lastModified());
    }

    public static void move(File src, File dst, Progress p) throws Exception {
        if (src.renameTo(dst)) return;          // same file system
        copy(src, dst, p);                       // SD <-> flash: copy, then delete
        delete(src, p);
    }

    public static void delete(File f, Progress p) throws Exception {
        if (f.isDirectory()) {
            File[] k = f.listFiles();
            if (k != null) for (File c : k) delete(c, p);
        }
        p.update(f.getName());
        if (!f.delete() && f.exists()) throw new Exception("Nicht löschbar: " + f.getName());
    }

    static boolean isInside(File child, File parent) {
        try {
            String c = child.getCanonicalPath(), pa = parent.getCanonicalPath();
            return c.equals(pa) || c.startsWith(pa + "/");
        } catch (Exception e) {
            return false;
        }
    }

    /** Recursive name search (case-insensitive substring). */
    public static void search(File dir, String q, List<File> out, int max) {
        File[] k = dir.listFiles();
        if (k == null) return;
        String lq = q.toLowerCase(Locale.GERMAN);
        for (File f : k) {
            if (out.size() >= max) return;
            if (f.getName().toLowerCase(Locale.GERMAN).contains(lq)) out.add(f);
            if (f.isDirectory() && !f.getName().startsWith(".")) search(f, q, out, max);
        }
    }
}
