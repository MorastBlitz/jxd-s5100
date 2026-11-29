package org.s5100.home;

import android.content.Context;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Small upload server for ROMs (like the PocketCHIP's UPLOAD page).
 * Root is /mnt/sdcard/ROMS. Access needs the PIN shown on the device; after login a
 * random session cookie is used. Uploads are raw PUT bodies streamed straight to disk.
 * Plain HTTP, meant for the home network only, and only running while switched on.
 */
public class WebServer implements Runnable {
    public static final int PORT = 8080;
    public static final File ROOT = new File(GameSystem.ROMS);

    private final Context ctx;
    private final String pin;
    private final String token;
    private ServerSocket server;
    private volatile boolean running;
    private int badLogins;
    private long lockedUntil;
    volatile long lastActivity = System.currentTimeMillis();
    volatile String lastAction = "";

    public WebServer(Context c) {
        ctx = c;
        SecureRandom r = new SecureRandom();
        pin = String.format(Locale.US, "%06d", r.nextInt(1000000));
        byte[] t = new byte[16];
        r.nextBytes(t);
        StringBuilder sb = new StringBuilder();
        for (byte b : t) sb.append(String.format("%02x", b));
        token = sb.toString();
    }

    public String pin() { return pin; }

    public boolean running() { return running; }

    public void start() throws Exception {
        ROOT.mkdirs();
        server = new ServerSocket();
        server.setReuseAddress(true);
        server.bind(new InetSocketAddress(PORT));
        running = true;
        Thread t = new Thread(this, "webserver");
        t.setDaemon(true);
        t.start();
    }

    public void stop() {
        running = false;
        try { if (server != null) server.close(); } catch (Exception ignored) {}
    }

    @Override public void run() {
        while (running) {
            try {
                final Socket s = server.accept();
                new Thread(new Runnable() {
                    @Override public void run() { handle(s); }
                }, "http").start();
            } catch (Exception e) {
                if (!running) return;
            }
        }
    }

    // ---------------------------------------------------------------- request handling

    private static class Req {
        String method, path, query = "";
        Map<String, String> headers = new HashMap<String, String>();
        Map<String, String> params = new HashMap<String, String>();
        InputStream in;
        long length;
    }

    private void handle(Socket s) {
        try {
            s.setSoTimeout(60000);
            InputStream in = s.getInputStream();
            OutputStream out = new BufferedOutputStream(s.getOutputStream(), 32768);
            Req r = parse(in);
            if (r != null) {
                lastActivity = System.currentTimeMillis();
                route(r, out);
            }
            out.flush();
        } catch (Exception ignored) {
        } finally {
            try { s.close(); } catch (Exception ignored) {}
        }
    }

    private static String readLine(InputStream in) throws Exception {
        StringBuilder sb = new StringBuilder();
        int c;
        while ((c = in.read()) != -1) {
            if (c == '\n') break;
            if (c != '\r') sb.append((char) c);
            if (sb.length() > 8192) throw new Exception("line too long");
        }
        return c == -1 && sb.length() == 0 ? null : sb.toString();
    }

    private Req parse(InputStream in) throws Exception {
        String first = readLine(in);
        if (first == null) return null;
        String[] p = first.split(" ");
        if (p.length < 2) return null;
        Req r = new Req();
        r.method = p[0];
        String target = p[1];
        int q = target.indexOf('?');
        r.path = URLDecoder.decode(q >= 0 ? target.substring(0, q) : target, "UTF-8");
        if (q >= 0) {
            r.query = target.substring(q + 1);
            for (String kv : r.query.split("&")) {
                int e = kv.indexOf('=');
                if (e > 0) r.params.put(URLDecoder.decode(kv.substring(0, e), "UTF-8"), URLDecoder.decode(kv.substring(e + 1), "UTF-8"));
            }
        }
        String l;
        while ((l = readLine(in)) != null && l.length() > 0) {
            int c = l.indexOf(':');
            if (c > 0) r.headers.put(l.substring(0, c).trim().toLowerCase(Locale.US), l.substring(c + 1).trim());
        }
        String cl = r.headers.get("content-length");
        r.length = cl != null ? Long.parseLong(cl) : 0;
        r.in = in;
        return r;
    }

    private boolean authed(Req r) {
        String c = r.headers.get("cookie");
        return c != null && c.contains("s5100=" + token);
    }

    private void route(Req r, OutputStream out) throws Exception {
        if (r.path.equals("/login") && r.method.equals("POST")) { login(r, out); return; }
        if (!authed(r)) {
            if (r.path.startsWith("/api") || r.path.startsWith("/dl")) { send(out, 403, "text/plain", "Nicht angemeldet"); return; }
            sendAsset(out, "web/login.html");
            return;
        }
        if (r.path.equals("/") || r.path.equals("/index.html")) { sendAsset(out, "web/index.html"); return; }
        if (r.path.equals("/api/list")) { list(r, out); return; }
        if (r.path.equals("/api/upload") && r.method.equals("PUT")) { upload(r, out); return; }
        if (r.path.equals("/api/mkdir") && r.method.equals("POST")) { mkdir(r, out); return; }
        if (r.path.equals("/api/delete") && r.method.equals("POST")) { delete(r, out); return; }
        if (r.path.equals("/api/info")) { info(out); return; }
        if (r.path.equals("/dl")) { download(r, out); return; }
        send(out, 404, "text/plain", "Nicht gefunden");
    }

    private void login(Req r, OutputStream out) throws Exception {
        String body = new String(readBody(r, 1024), "UTF-8");
        String given = "";
        for (String kv : body.split("&")) if (kv.startsWith("pin=")) given = URLDecoder.decode(kv.substring(4), "UTF-8").trim();
        synchronized (this) {
            if (System.currentTimeMillis() < lockedUntil) { send(out, 429, "text/plain", "Zu viele Versuche, bitte 1 Minute warten"); return; }
            if (!given.equals(pin)) {
                if (++badLogins >= 5) { lockedUntil = System.currentTimeMillis() + 60000; badLogins = 0; }
                redirect(out, "/?falsch=1", null);
                return;
            }
            badLogins = 0;
        }
        redirect(out, "/", "s5100=" + token + "; Path=/; HttpOnly");
    }

    // ---------------------------------------------------------------- file API

    /** Resolve a client path below ROOT; null if it escapes. */
    private static File resolve(String rel) throws Exception {
        if (rel == null) rel = "";
        File f = new File(ROOT, rel);
        String root = ROOT.getCanonicalPath(), c = f.getCanonicalPath();
        return c.equals(root) || c.startsWith(root + "/") ? f : null;
    }

    private static boolean validName(String n) {
        return n != null && n.length() > 0 && n.length() < 250 && !n.contains("/") && !n.equals(".") && !n.equals("..");
    }

    private void list(Req r, OutputStream out) throws Exception {
        File d = resolve(r.params.get("path"));
        if (d == null || !d.isDirectory()) { send(out, 404, "text/plain", "Ordner nicht gefunden"); return; }
        File[] k = d.listFiles();
        if (k == null) k = new File[0];
        Arrays.sort(k, new Comparator<File>() {
            @Override public int compare(File a, File b) {
                if (a.isDirectory() != b.isDirectory()) return a.isDirectory() ? -1 : 1;
                return a.getName().compareToIgnoreCase(b.getName());
            }
        });
        StringBuilder sb = new StringBuilder("[");
        for (File f : k) {
            if (f.getName().startsWith(".")) continue;
            if (sb.length() > 1) sb.append(',');
            sb.append("{\"n\":").append(json(f.getName())).append(",\"d\":").append(f.isDirectory())
              .append(",\"s\":").append(f.isFile() ? f.length() : 0).append(",\"t\":").append(f.lastModified()).append('}');
        }
        sb.append(']');
        send(out, 200, "application/json", sb.toString());
    }

    private void upload(Req r, OutputStream out) throws Exception {
        File d = resolve(r.params.get("path"));
        String rel = r.params.get("name");                  // may contain sub folders (folder upload)
        if (d == null || rel == null) { send(out, 400, "text/plain", "Ungültig"); return; }
        File target = resolve(new File(r.params.get("path") == null ? "" : r.params.get("path"), rel).getPath());
        if (target == null || !validName(target.getName())) { send(out, 400, "text/plain", "Ungültiger Name"); return; }
        target.getParentFile().mkdirs();
        File tmp = new File(target.getParentFile(), "." + target.getName() + ".part");
        lastAction = "Empfange " + target.getName();
        long left = r.length;
        byte[] buf = new byte[65536];
        OutputStream o = new FileOutputStream(tmp);
        try {
            while (left > 0) {
                int n = r.in.read(buf, 0, (int) Math.min(buf.length, left));
                if (n < 0) throw new Exception("abgebrochen");
                o.write(buf, 0, n);
                left -= n;
                lastActivity = System.currentTimeMillis();
            }
        } catch (Exception e) {
            o.close();
            tmp.delete();
            lastAction = "Abgebrochen: " + target.getName();
            throw e;
        }
        o.close();
        if (target.exists()) target.delete();
        if (!tmp.renameTo(target)) { tmp.delete(); send(out, 500, "text/plain", "Speichern fehlgeschlagen"); return; }
        lastAction = "Empfangen: " + target.getName();
        send(out, 200, "text/plain", "OK");
    }

    private void mkdir(Req r, OutputStream out) throws Exception {
        File d = resolve(r.params.get("path"));
        String n = r.params.get("name");
        if (d == null || !validName(n)) { send(out, 400, "text/plain", "Ungültiger Name"); return; }
        send(out, new File(d, n).mkdirs() ? 200 : 500, "text/plain", "OK");
    }

    private void delete(Req r, OutputStream out) throws Exception {
        File f = resolve(r.params.get("path"));
        if (f == null || f.getCanonicalPath().equals(ROOT.getCanonicalPath())) { send(out, 400, "text/plain", "Ungültig"); return; }
        FileOps.delete(f, new FileOps.Progress() {
            @Override public void update(String what) {}
            @Override public boolean cancelled() { return false; }
        });
        lastAction = "Gelöscht: " + f.getName();
        send(out, 200, "text/plain", "OK");
    }

    private void info(OutputStream out) throws Exception {
        android.os.StatFs st = new android.os.StatFs(ROOT.getPath());
        long free = (long) st.getAvailableBlocks() * st.getBlockSize();
        send(out, 200, "application/json", "{\"free\":" + free + "}");
    }

    private void download(Req r, OutputStream out) throws Exception {
        File f = resolve(r.params.get("path"));
        if (f == null || !f.isFile()) { send(out, 404, "text/plain", "Nicht gefunden"); return; }
        String h = "HTTP/1.0 200 OK\r\nContent-Type: application/octet-stream\r\nContent-Length: " + f.length()
            + "\r\nContent-Disposition: attachment; filename=\"" + f.getName().replace("\"", "") + "\"\r\nConnection: close\r\n\r\n";
        out.write(h.getBytes("UTF-8"));
        InputStream in = new FileInputStream(f);
        byte[] buf = new byte[65536];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        in.close();
    }

    // ---------------------------------------------------------------- helpers

    private static byte[] readBody(Req r, int max) throws Exception {
        int n = (int) Math.min(r.length, max);
        byte[] b = new byte[n];
        int off = 0;
        while (off < n) {
            int k = r.in.read(b, off, n - off);
            if (k < 0) break;
            off += k;
        }
        return off == n ? b : Arrays.copyOf(b, off);
    }

    private static String json(String s) {
        StringBuilder sb = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            if (c == '"' || c == '\\') sb.append('\\').append(c);
            else if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
            else sb.append(c);
        }
        return sb.append('"').toString();
    }

    private static void send(OutputStream out, int code, String type, String body) throws Exception {
        byte[] b = body.getBytes("UTF-8");
        String h = "HTTP/1.0 " + code + " " + (code == 200 ? "OK" : "Error") + "\r\nContent-Type: " + type
            + "; charset=utf-8\r\nContent-Length: " + b.length + "\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n";
        out.write(h.getBytes("UTF-8"));
        out.write(b);
    }

    private static void redirect(OutputStream out, String to, String cookie) throws Exception {
        String h = "HTTP/1.0 303 See Other\r\nLocation: " + to + "\r\n" + (cookie != null ? "Set-Cookie: " + cookie + "\r\n" : "")
            + "Content-Length: 0\r\nConnection: close\r\n\r\n";
        out.write(h.getBytes("UTF-8"));
    }

    private void sendAsset(OutputStream out, String name) throws Exception {
        InputStream in = ctx.getAssets().open(name);
        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        in.close();
        send(out, 200, "text/html", bo.toString("UTF-8"));
    }
}
