package com.hy2phone.app;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.text.method.ScrollingMovementMethod;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.RandomAccessFile;

public class MainActivity extends Activity {

    private TextView statusView;
    private TextView linkView;
    private TextView logView;
    private Button toggleBtn;
    private EditText editHost, editPort, editLocalPort, editSni, editPassword, editRemark;
    private final Handler handler = new Handler();
    private Runnable refresher;

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(16), dp(16), dp(16));
        scroll.addView(root);
        setContentView(scroll);

        // 标题
        TextView title = new TextView(this);
        title.setText("Hy2Phone · hysteria2 代理服务端");
        title.setTextSize(20);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        // 状态
        statusView = new TextView(this);
        statusView.setTextSize(16);
        statusView.setPadding(0, dp(12), 0, dp(4));
        root.addView(statusView);

        // 启停按钮
        toggleBtn = new Button(this);
        toggleBtn.setTextSize(18);
        root.addView(toggleBtn);
        toggleBtn.setOnClickListener(v -> toggle());

        // 分享链接
        TextView linkLabel = new TextView(this);
        linkLabel.setText("代理链接（长按或点复制）：");
        linkLabel.setPadding(0, dp(16), 0, dp(4));
        root.addView(linkLabel);

        linkView = new TextView(this);
        linkView.setTextSize(13);
        linkView.setTextIsSelectable(true);
        linkView.setTypeface(Typeface.MONOSPACE);
        linkView.setBackgroundColor(0xFFECEFF1);
        linkView.setPadding(dp(10), dp(10), dp(10), dp(10));
        root.addView(linkView);

        Button copyBtn = new Button(this);
        copyBtn.setText("复制链接");
        root.addView(copyBtn);
        copyBtn.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("hy2", linkView.getText().toString()));
            Toast.makeText(this, "已复制", Toast.LENGTH_SHORT).show();
        });

        // 配置编辑区
        TextView confLabel = new TextView(this);
        confLabel.setText("配置（改完后需重启服务生效）：");
        confLabel.setPadding(0, dp(16), 0, dp(4));
        root.addView(confLabel);

        editHost = addField(root, "服务器地址（frps 公网入口）", Hy2.host(this));
        editPort = addField(root, "服务器端口（frps UDP 转发端口）", Hy2.port(this));
        editLocalPort = addField(root, "本机监听端口（frpc localPort）", Hy2.localPort(this));
        editSni = addField(root, "SNI 伪装域名", Hy2.sni(this));
        editPassword = addField(root, "认证密码", Hy2.password(this));
        editRemark = addField(root, "链接备注名", Hy2.remark(this));

        Button saveBtn = new Button(this);
        saveBtn.setText("保存配置");
        root.addView(saveBtn);
        saveBtn.setOnClickListener(v -> {
            Hy2.put(this, "host", editHost.getText().toString().trim());
            Hy2.put(this, "port", editPort.getText().toString().trim());
            Hy2.put(this, "localPort", editLocalPort.getText().toString().trim());
            Hy2.put(this, "sni", editSni.getText().toString().trim());
            Hy2.put(this, "password", editPassword.getText().toString().trim());
            Hy2.put(this, "remark", editRemark.getText().toString().trim());
            refreshLink();
            Toast.makeText(this, "已保存", Toast.LENGTH_SHORT).show();
        });

        // 日志
        TextView logLabel = new TextView(this);
        logLabel.setText("运行日志：");
        logLabel.setPadding(0, dp(16), 0, dp(4));
        root.addView(logLabel);

        logView = new TextView(this);
        logView.setTextSize(11);
        logView.setTypeface(Typeface.MONOSPACE);
        logView.setBackgroundColor(0xFF263238);
        logView.setTextColor(Color.WHITE);
        logView.setPadding(dp(10), dp(10), dp(10), dp(10));
        logView.setMinLines(8);
        logView.setMovementMethod(new ScrollingMovementMethod());
        root.addView(logView);

        refreshLink();

        refresher = new Runnable() {
            @Override
            public void run() {
                refreshStatus();
                refreshLog();
                handler.postDelayed(this, 1500);
            }
        };
    }

    private EditText addField(ViewGroup root, String label, String val) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(13);
        root.addView(tv);
        EditText et = new EditText(this);
        et.setText(val);
        et.setSingleLine(true);
        et.setTextSize(14);
        root.addView(et);
        return et;
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.post(refresher);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(refresher);
    }

    private void toggle() {
        Intent i = new Intent(this, Hy2Service.class);
        if (Hy2Service.running) {
            i.setAction("stop");
            startService(i);
        } else {
            if (Build.VERSION.SDK_INT >= 26) {
                startForegroundService(i);
            } else {
                startService(i);
            }
        }
        handler.postDelayed(this::refreshStatus, 800);
    }

    private void refreshStatus() {
        if (Hy2Service.running) {
            long sec = (System.currentTimeMillis() - Hy2Service.startTime) / 1000;
            statusView.setText("状态：● 运行中（已运行 " + sec + " 秒）");
            statusView.setTextColor(0xFF2E7D32);
            toggleBtn.setText("停止代理服务");
        } else {
            statusView.setText("状态：○ 未运行");
            statusView.setTextColor(0xFFC62828);
            toggleBtn.setText("启动代理服务");
        }
    }

    private void refreshLink() {
        linkView.setText(Hy2.shareLink(this));
    }

    private void refreshLog() {
        try {
            java.io.File f = Hy2.logFile(this);
            if (!f.exists()) {
                logView.setText("（暂无日志）");
                return;
            }
            long len = f.length();
            long start = Math.max(0, len - 3000);
            RandomAccessFile raf = new RandomAccessFile(f, "r");
            raf.seek(start);
            byte[] buf = new byte[(int) (len - start)];
            raf.readFully(buf);
            raf.close();
            logView.setText(new String(buf).replaceAll("\\x1b\\[[0-9;]*m", ""));
        } catch (Exception e) {
            logView.setText("（读取日志失败）");
        }
    }
}
