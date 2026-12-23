package id.animasiid.ninjadesa;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothServerSocket;
import android.bluetooth.BluetoothSocket;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * PvP Bluetooth v2.9.0: RFCOMM (SPP) dengan protokol baris yang sama
 * persis dengan WiFi LAN — stream socket Bluetooth diserahkan ke
 * Lan.Session (host otoritatif, chat, loadout 8, mode tim, kode
 * ruangan). Izin: Android 12+ BLUETOOTH_CONNECT/SCAN, di bawahnya
 * izin lama + lokasi untuk pencarian; diminta saat fitur dipakai.
 * Semua kegagalan menghasilkan pesan Bahasa Indonesia yang jelas.
 */
public final class BtPvp {
    private BtPvp() {}

    public interface Listener {
        void onStatus(String msg);
        void onSession(Lan.Session session);
        void onDevices(List<DeviceInfo> devices);
        void onError(String msg);
    }

    public static final class DeviceInfo {
        public final String name;
        public final String address;
        public final boolean paired;
        DeviceInfo(String name, String address, boolean paired) {
            this.name = name; this.address = address; this.paired = paired;
        }
    }

    private static BluetoothAdapter adapter(Context ctx) {
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                BluetoothManager mgr = ctx.getSystemService(BluetoothManager.class);
                return mgr != null ? mgr.getAdapter() : null;
            }
            return BluetoothAdapter.getDefaultAdapter();
        } catch (Exception e) {
            return null;
        }
    }

    /** Pesan bila Bluetooth tidak bisa dipakai, null bila siap. */
    public static String unavailableReason(Context ctx) {
        BluetoothAdapter a = adapter(ctx);
        if (a == null)
            return "HP ini tidak punya Bluetooth, jadi PvP Bluetooth "
                    + "tidak bisa dipakai. Pakai PvP WiFi.";
        if (!a.isEnabled())
            return "Bluetooth masih mati. Nyalakan Bluetooth dulu, "
                    + "lalu coba lagi.";
        return null;
    }

    public static boolean isEnabled(Context ctx) {
        BluetoothAdapter a = adapter(ctx);
        return a != null && a.isEnabled();
    }

    public static Intent enableIntent() {
        return new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE);
    }

    /** Minta HP terlihat perangkat lain 120 detik (untuk host). */
    public static Intent discoverableIntent() {
        Intent i = new Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE);
        i.putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 120);
        return i;
    }

    @SuppressLint("MissingPermission")
    public static List<DeviceInfo> pairedDevices(Context ctx) {
        List<DeviceInfo> out = new ArrayList<>();
        BluetoothAdapter a = adapter(ctx);
        if (a == null) return out;
        try {
            Set<BluetoothDevice> bonded = a.getBondedDevices();
            if (bonded != null) for (BluetoothDevice d : bonded) {
                String name = d.getName();
                out.add(new DeviceInfo(name != null ? name : "Perangkat",
                        d.getAddress(), true));
            }
        } catch (SecurityException ignored) {
            // Izin belum diberikan; pemanggil meminta izin lebih dulu.
        }
        return out;
    }

    private static volatile BluetoothServerSocket serverSocket;
    private static volatile BluetoothSocket clientSocket;
    private static volatile boolean listening = false;

    /** Host: dengarkan RFCOMM, satu tamu masuk = sesi PvP host. */
    @SuppressLint("MissingPermission")
    public static void host(final Context ctx, final Lan.Callback cb,
                            final Profile profile, final String code,
                            final int mode, final Listener listener) {
        closeAll();
        final BluetoothAdapter a = adapter(ctx);
        String reason = unavailableReason(ctx);
        if (reason != null) { listener.onError(reason); return; }
        listening = true;
        listener.onStatus("Menunggu lawan Bluetooth… Buat HP ini terlihat "
                + "(tombol Terlihat), lalu lawan memilih HP ini dari "
                + "daftar perangkatnya. Kode ruangan: " + code);
        new Thread(() -> {
            try {
                serverSocket = a.listenUsingRfcommWithServiceRecord(
                        V29.BT_SERVICE_NAME, UUID.fromString(V29.BT_UUID));
                BluetoothSocket socket = serverSocket.accept();
                clientSocket = socket;
                listening = false;
                try { serverSocket.close(); } catch (Exception ignored) {}
                Lan.Session session = Lan.Session.hostOverStreams(
                        cb, profile, code, mode,
                        socket.getInputStream(), socket.getOutputStream(),
                        BtPvp::closeAll);
                listener.onSession(session);
            } catch (SecurityException e) {
                listening = false;
                listener.onError("Izin Bluetooth ditolak. Izinkan "
                        + "perangkat terdekat/Bluetooth untuk Ninja Desa "
                        + "di Pengaturan HP, lalu coba lagi.");
            } catch (IOException e) {
                if (listening) {
                    listening = false;
                    listener.onError("Ruang Bluetooth gagal dibuat: "
                            + e.getMessage());
                }
            }
        }, "bt-host").start();
    }

    /** Tamu: sambungkan ke perangkat pilihan dari daftar. */
    @SuppressLint("MissingPermission")
    public static void join(final Context ctx, final String address,
                            final Lan.Callback cb, final Profile profile,
                            final String code, final Listener listener) {
        closeAll();
        final BluetoothAdapter a = adapter(ctx);
        String reason = unavailableReason(ctx);
        if (reason != null) { listener.onError(reason); return; }
        listener.onStatus("Menyambungkan Bluetooth ke " + address + "…");
        new Thread(() -> {
            try {
                try { a.cancelDiscovery(); } catch (Exception ignored) {}
                BluetoothDevice device = a.getRemoteDevice(address);
                BluetoothSocket socket = device.createRfcommSocketToServiceRecord(
                        UUID.fromString(V29.BT_UUID));
                clientSocket = socket;
                socket.connect();
                Lan.Session session = Lan.Session.guestOverStreams(
                        cb, profile, code,
                        socket.getInputStream(), socket.getOutputStream(),
                        BtPvp::closeAll);
                listener.onSession(session);
            } catch (SecurityException e) {
                listener.onError("Izin Bluetooth ditolak. Izinkan "
                        + "perangkat terdekat/Bluetooth untuk Ninja Desa "
                        + "di Pengaturan HP, lalu coba lagi.");
            } catch (Exception e) {
                listener.onError("Gagal tersambung Bluetooth. Pastikan "
                        + "lawan sudah membuat ruang Bluetooth, kedua HP "
                        + "berdekatan, dan kode ruangan sama. ("
                        + e.getMessage() + ")");
            }
        }, "bt-guest").start();
    }

    private static BroadcastReceiver discoveryReceiver;

    /** Cari perangkat sekitar; hasil dikirim bertahap ke listener. */
    @SuppressLint("MissingPermission")
    public static void discover(final Context ctx, final Listener listener) {
        final BluetoothAdapter a = adapter(ctx);
        String reason = unavailableReason(ctx);
        if (reason != null) { listener.onError(reason); return; }
        stopDiscovery(ctx);
        final List<DeviceInfo> found = new ArrayList<>(pairedDevices(ctx));
        listener.onDevices(new ArrayList<>(found));
        listener.onStatus("Mencari perangkat Bluetooth sekitar… "
                + "lawan harus membuat ruang Bluetooth dan HP-nya terlihat.");
        discoveryReceiver = new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent intent) {
                String action = intent.getAction();
                if (BluetoothDevice.ACTION_FOUND.equals(action)) {
                    BluetoothDevice d = intent.getParcelableExtra(
                            BluetoothDevice.EXTRA_DEVICE);
                    if (d == null) return;
                    String name;
                    try { name = d.getName(); }
                    catch (SecurityException e) { name = null; }
                    boolean exists = false;
                    for (DeviceInfo info : found)
                        if (info.address.equals(d.getAddress())) exists = true;
                    if (!exists) {
                        found.add(new DeviceInfo(
                                name != null ? name : "Perangkat",
                                d.getAddress(), false));
                        listener.onDevices(new ArrayList<>(found));
                    }
                } else if (BluetoothAdapter.ACTION_DISCOVERY_FINISHED
                        .equals(action)) {
                    if (found.isEmpty())
                        listener.onStatus("Tidak ada perangkat Bluetooth "
                                + "ditemukan. Pastikan Bluetooth lawan "
                                + "menyala, HP-nya terlihat, dan berdekatan, "
                                + "lalu cari lagi.");
                    else
                        listener.onStatus("Pencarian selesai. Ketuk "
                                + "perangkat lawan untuk bergabung.");
                }
            }
        };
        IntentFilter filter = new IntentFilter(BluetoothDevice.ACTION_FOUND);
        filter.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED);
        try {
            ctx.registerReceiver(discoveryReceiver, filter);
            if (!a.startDiscovery())
                listener.onError("Pencarian Bluetooth gagal dimulai. "
                        + "Periksa izin perangkat terdekat, lalu coba lagi.");
        } catch (SecurityException e) {
            listener.onError("Izin pencarian Bluetooth ditolak. Izinkan "
                    + "perangkat terdekat/Bluetooth untuk Ninja Desa di "
                    + "Pengaturan HP, lalu coba lagi.");
        }
    }

    public static void stopDiscovery(Context ctx) {
        try {
            BluetoothAdapter a = adapter(ctx);
            if (a != null) a.cancelDiscovery();
        } catch (Exception ignored) {}
        if (discoveryReceiver != null) {
            try { ctx.unregisterReceiver(discoveryReceiver); }
            catch (Exception ignored) {}
            discoveryReceiver = null;
        }
    }

    public static void closeAll() {
        listening = false;
        try { if (serverSocket != null) serverSocket.close(); }
        catch (Exception ignored) {}
        try { if (clientSocket != null) clientSocket.close(); }
        catch (Exception ignored) {}
        serverSocket = null;
        clientSocket = null;
    }
}
