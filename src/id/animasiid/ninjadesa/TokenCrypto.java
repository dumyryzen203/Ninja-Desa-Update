package id.animasiid.ninjadesa;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Enkripsi token opsional dengan AES-GCM. Kuncinya disediakan Android
 * Keystore di perangkat (lihat Updater.java); kelas ini murni agar
 * logikanya bisa diuji di desktop dengan kunci biasa.
 *
 * Token GitHub TIDAK wajib: repo pembaruan publik dan updater default
 * mengunduh tanpa token. Ini hanya opsi tersembunyi bila repo suatu
 * saat dijadikan privat.
 */
public final class TokenCrypto {
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;

    private TokenCrypto() {}

    /** Hasil: Base64(iv || ciphertext). */
    public static String encrypt(SecretKey key, String plain) throws Exception {
        byte[] iv = new byte[IV_BYTES];
        new SecureRandom().nextBytes(iv);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
        byte[] ct = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
        byte[] joined = new byte[iv.length + ct.length];
        System.arraycopy(iv, 0, joined, 0, iv.length);
        System.arraycopy(ct, 0, joined, iv.length, ct.length);
        return Base64.getEncoder().encodeToString(joined);
    }

    public static String decrypt(SecretKey key, String encoded) throws Exception {
        byte[] joined = Base64.getDecoder().decode(encoded);
        if (joined.length <= IV_BYTES) throw new IllegalArgumentException("token tersimpan rusak");
        byte[] iv = new byte[IV_BYTES];
        System.arraycopy(joined, 0, iv, 0, IV_BYTES);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
        byte[] plain = cipher.doFinal(joined, IV_BYTES, joined.length - IV_BYTES);
        return new String(plain, StandardCharsets.UTF_8);
    }
}
