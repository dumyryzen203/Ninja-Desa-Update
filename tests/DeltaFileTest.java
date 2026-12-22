package id.animasiid.ninjadesa;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Uji patch delta berkas sungguhan: APK lama + patch .gz.b64 harus
 * menghasilkan APK baru byte-identik.
 * Pakai: DeltaFileTest APK_LAMA APK_BARU PATCH.gz.b64 [PATCH2...]
 */
public class DeltaFileTest {
    public static void main(String[] args) throws Exception {
        byte[] oldApk = Files.readAllBytes(Paths.get(args[0]));
        byte[] newApk = Files.readAllBytes(Paths.get(args[1]));
        List<String> chunks = new ArrayList<>();
        for (int i = 2; i < args.length; i++)
            chunks.add(new String(Files.readAllBytes(Paths.get(args[i])), StandardCharsets.UTF_8));
        byte[] patch = UpdaterCore.gunzip(
                UpdaterCore.decodeBase64Chunks(chunks), DeltaPatch.MAX_APK_BYTES);
        byte[] result = DeltaPatch.apply(oldApk, patch);
        boolean identical = Arrays.equals(result, newApk);
        System.out.println("hasil " + result.length + " byte, sha256 "
                + UpdaterCore.sha256Hex(result));
        System.out.println("target " + newApk.length + " byte, sha256 "
                + UpdaterCore.sha256Hex(newApk));
        System.out.println(identical ? "PATCH IDENTIK" : "PATCH TIDAK IDENTIK");
        // patch rusak harus ditolak
        byte[] bad = patch.clone();
        bad[bad.length - 1] ^= 0x55;
        boolean rejected = false;
        try {
            byte[] r = DeltaPatch.apply(oldApk, bad);
            rejected = !UpdaterCore.sha256Hex(r).equals(UpdaterCore.sha256Hex(newApk));
        } catch (IllegalArgumentException e) {
            rejected = true;
        }
        System.out.println(rejected ? "PATCH RUSAK TERDETEKSI" : "PATCH RUSAK LOLOS (GAGAL)");
        System.exit(identical && rejected ? 0 : 1);
    }
}
