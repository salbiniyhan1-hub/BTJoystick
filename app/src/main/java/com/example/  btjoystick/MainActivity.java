package com.example.btjoystick;

import android.Manifest;
import android.app.*;
import android.bluetooth.*;
import android.content.Intent;
import android.os.*;
import android.widget.*;
import java.util.*;

public class MainActivity extends Activity {
    // Gamepad: 8 buttons + 4 axes (X, Y, Z, Rz)
    private static final byte[] DESCRIPTOR = {
        0x05,0x01, 0x09,0x05, (byte)0xA1,0x01, (byte)0x85,0x01,
        0x05,0x09, 0x19,0x01, 0x29,0x08, 0x15,0x00, 0x25,0x01,
        0x75,0x01, (byte)0x95,0x08, (byte)0x81,0x02,
        0x05,0x01, 0x09,0x30, 0x09,0x31, 0x09,0x32, 0x09,0x35,
        0x15,(byte)0x81, 0x25,0x7F, 0x75,0x08, (byte)0x95,0x04, (byte)0x81,0x02,
        (byte)0xC0
    };

    private BluetoothAdapter adapter;
    private BluetoothHidDevice hid;
    private BluetoothDevice host;
    private TextView status;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        LinearLayout bar = new LinearLayout(this);
        Button visible = new Button(this); visible.setText("Make visible");
        Button connect = new Button(this); connect.setText("Connect");
        status = new TextView(this); status.setText("Starting...");
        status.setPadding(30, 0, 0, 0);
        bar.addView(visible); bar.addView(connect); bar.addView(status);
        root.addView(bar);
        root.addView(new PadView(this, this::send), new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);

        visible.setOnClickListener(v -> {
            if (hid == null) { start(); return; }
            startActivity(new Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE)
                .putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 120));
        });
        connect.setOnClickListener(v -> pickDevice());

        if (Build.VERSION.SDK_INT >= 31)
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_ADVERTISE}, 1);
        else start();
    }

    @Override public void onRequestPermissionsResult(int code, String[] p, int[] results) {
        for (int r : results) if (r != 0) { show("Allow the Nearby devices permission"); return; }
        start();
    }

    private void start() {
        if (hid != null) return;
        if (Build.VERSION.SDK_INT >= 31 &&
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != 0) return;
        adapter = getSystemService(BluetoothManager.class).getAdapter();
        if (adapter == null || !adapter.isEnabled()) {
            show("Turn Bluetooth on, then tap Make visible"); return;
        }
        boolean ok = adapter.getProfileProxy(this, new BluetoothProfile.ServiceListener() {
            public void onServiceConnected(int profile, BluetoothProfile proxy) {
                hid = (BluetoothHidDevice) proxy;
                register();
            }
            public void onServiceDisconnected(int profile) { hid = null; host = null; }
        }, BluetoothProfile.HID_DEVICE);
        if (!ok) show("This phone does not support Bluetooth HID");
    }

    private void register() {
        BluetoothHidDeviceAppSdpSettings sdp = new BluetoothHidDeviceAppSdpSettings(
            "BT Joystick", "Phone gamepad", "Example",
            BluetoothHidDevice.SUBCLASS2_GAMEPAD, DESCRIPTOR);
        hid.registerApp(sdp, null, null, getMainExecutor(), new BluetoothHidDevice.Callback() {
            @Override public void onAppStatusChanged(BluetoothDevice d, boolean registered) {
                show(registered ? "Ready. Pair from your device, or tap Connect" : "Not registered");
            }
            @Override public void onConnectionStateChanged(BluetoothDevice d, int state) {
                if (state == BluetoothProfile.STATE_CONNECTED) { host = d; show("Connected: " + d.getName()); }
                else if (state == BluetoothProfile.STATE_DISCONNECTED) { host = null; show("Disconnected"); }
            }
        });
    }

    private void pickDevice() {
        if (hid == null) { start(); return; }
        List<BluetoothDevice> list = new ArrayList<>(adapter.getBondedDevices());
        String[] names = new String[list.size()];
        for (int i = 0; i < names.length; i++) names[i] = list.get(i).getName();
        new AlertDialog.Builder(this).setTitle("Paired devices")
            .setItems(names, (d, i) -> hid.connect(list.get(i))).show();
    }

    private void send(byte[] report) {
        if (hid != null && host != null) hid.sendReport(host, 1, report);
    }

    private void show(String s) { status.setText(s); }

    @Override protected void onDestroy() {
        if (hid != null) {
            hid.unregisterApp();
            adapter.closeProfileProxy(BluetoothProfile.HID_DEVICE, hid);
        }
        super.onDestroy();
    }
}
