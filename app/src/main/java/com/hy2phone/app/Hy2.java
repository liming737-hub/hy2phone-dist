package com.hy2phone.app;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.SecureRandom;

/**
 * 配置与文件管理：密码、端口、证书提取、生成 hysteria2 的 yaml 配置。
 */
public class Hy2 {

    public static final String PREF = "hy2conf";

    public static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public static String get(Context c, String key, String def) {
        return prefs(c).getString(key, def);
    }

    public static void put(Context c, String key, String val) {
        prefs(c).edit().putString(key, val).apply();
    }

    /** 首次运行生成随机密码并保存 */
    public static String password(Context c) {
        String pw = prefs(c).getString("password", null);
        if (pw == null || pw.isEmpty()) {
            byte[] b = new byte[12];
            new SecureRandom().nextBytes(b);
            StringBuilder sb = new StringBuilder();
            for (byte x : b) sb.append(String.format("%02x", x));
            pw = sb.toString();
            put(c, "password", pw);
        }
        return pw;
    }

    public static String host(Context c)      { return get(c, "host", "47.108.148.243"); }
    public static String port(Context c)      { return get(c, "port", "24443"); }
    public static String localPort(Context c) { return get(c, "localPort", "34443"); }
    public static String sni(Context c)       { return get(c, "sni", "www.bing.com"); }
    public static String remark(Context c)    { return get(c, "remark", "Phone-HY2"); }

    /** 提取 assets 里的证书到 filesDir（只需一次） */
    public static void extractCerts(Context c) throws IOException {
        String[] names = {"cert.pem", "key.pem"};
        for (String n : names) {
            File out = new File(c.getFilesDir(), n);
            if (out.exists() && out.length() > 0) continue;
            try (InputStream in = c.getAssets().open(n);
                 FileOutputStream fos = new FileOutputStream(out)) {
                byte[] buf = new byte[8192];
                int r;
                while ((r = in.read(buf)) != -1) fos.write(buf, 0, r);
            }
        }
    }

    /** 生成 hysteria2 服务端 yaml 配置 */
    public static File writeConfig(Context c) throws IOException {
        extractCerts(c);
        File dir = c.getFilesDir();
        String yaml =
                "listen: 127.0.0.1:" + localPort(c) + "\n" +
                "\n" +
                "tls:\n" +
                "  cert: " + new File(dir, "cert.pem").getAbsolutePath() + "\n" +
                "  key: " + new File(dir, "key.pem").getAbsolutePath() + "\n" +
                "\n" +
                "auth:\n" +
                "  type: password\n" +
                "  password: " + password(c) + "\n" +
                "\n" +
                "masquerade:\n" +
                "  type: proxy\n" +
                "  proxy:\n" +
                "    url: https://www.bing.com\n" +
                "    rewriteHost: true\n";
        File f = new File(dir, "server.yaml");
        try (FileOutputStream fos = new FileOutputStream(f)) {
            fos.write(yaml.getBytes("UTF-8"));
        }
        return f;
    }

    /** hysteria2 二进制路径（以 jniLib 形式打包进 APK，安装时解压到 nativeLibraryDir） */
    public static String binaryPath(Context c) {
        return c.getApplicationInfo().nativeLibraryDir + "/libhy2.so";
    }

    /** 生成客户端分享链接 */
    public static String shareLink(Context c) {
        try {
            String rem = java.net.URLEncoder.encode(remark(c), "UTF-8");
            return "hysteria2://" + password(c) + "@" + host(c) + ":" + port(c)
                    + "/?insecure=1&sni=" + sni(c) + "#" + rem;
        } catch (Exception e) {
            return "";
        }
    }

    public static File logFile(Context c) {
        return new File(c.getFilesDir(), "hy2.log");
    }
}
