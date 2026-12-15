package io.github.countyclaaw4.carrotcraftsortingpatch.update;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;

/**
 * クライアントに埋め込んだ信頼する公開鍵（レビュー者の Ed25519 公開鍵）。
 * <p>
 * 鍵はリリースの外（クライアント JAR の中）に置く。攻撃者がリリースを差し替えても、
 * 今インストールされているクライアントは、この埋め込みの鍵で新しいリリースを検証するため通らない。
 * </p>
 * <p>
 * 公開鍵ファイルの形式は次の2行。
 * <pre>
 * carrotrecipelink-pub v1
 * &lt;SubjectPublicKeyInfo の DER を base64 にしたもの（Ed25519 は44バイト）&gt;
 * </pre>
 * 鍵を追加するときは、この2行目の base64 を {@link #EMBEDDED_PUBLIC_KEYS} に加える。
 * 鍵が1つも無いと、自動更新はすべて拒否される（fail closed）。
 * </p>
 */
public final class TrustedKeys {

    /** 署名者の鍵。id は公開鍵の SHA-256 の先頭8バイト。 */
    public record TrustedKey(byte[] id, byte[] publicKey) {
    }

    /** 埋め込みの公開鍵（SubjectPublicKeyInfo の DER を base64 にしたもの）。 */
    private static final List<String> EMBEDDED_PUBLIC_KEYS = List.of();

    /** 必要な署名者数。現状はレビュー者1人のため 1。 */
    public static final int REQUIRED_SIGNERS = 1;

    static final String PUBLIC_KEY_HEADER = "carrotrecipelink-pub v1";

    /** SubjectPublicKeyInfo（Ed25519）の先頭12バイト。 */
    static final byte[] X509_ED25519_PREFIX = {
            0x30, 0x2a, 0x30, 0x05, 0x06, 0x03, 0x2b, 0x65, 0x70, 0x03, 0x21, 0x00
    };

    private static final int ID_LENGTH = 8;
    private static final int RAW_KEY_LENGTH = 32;

    private TrustedKeys() {
    }

    /** 埋め込みの信頼鍵一覧。 */
    public static List<TrustedKey> embedded() {
        List<TrustedKey> keys = new ArrayList<>();
        for (String base64 : EMBEDDED_PUBLIC_KEYS) {
            keys.add(fromSpki(Base64.getDecoder().decode(base64.trim())));
        }
        return List.copyOf(keys);
    }

    /**
     * 公開鍵ファイルの全文から鍵を読む（ヘッダー行と base64 の2行）。
     *
     * @throws IllegalArgumentException 形式が正しくないとき
     */
    public static TrustedKey parsePublicKeyFile(String text) {
        String[] lines = text.trim().split("\\R");
        if (lines.length != 2 || !PUBLIC_KEY_HEADER.equals(lines[0].trim())) {
            throw new IllegalArgumentException("公開鍵ファイルの形式が正しくありません");
        }
        return fromSpki(Base64.getDecoder().decode(lines[1].trim()));
    }

    /** 16進数の文字列をバイト列にする（鍵IDの比較用）。 */
    static byte[] hexToBytes(String hex) {
        return HexFormat.of().parseHex(hex);
    }

    private static TrustedKey fromSpki(byte[] spki) {
        if (spki.length != X509_ED25519_PREFIX.length + RAW_KEY_LENGTH
                || !Arrays.equals(Arrays.copyOf(spki, X509_ED25519_PREFIX.length), X509_ED25519_PREFIX)) {
            throw new IllegalArgumentException("Ed25519 の公開鍵ではありません");
        }
        byte[] raw = Arrays.copyOfRange(spki, X509_ED25519_PREFIX.length, spki.length);
        return new TrustedKey(idOf(raw), raw);
    }

    /** 生の公開鍵から鍵IDを作る（SHA-256 の先頭8バイト）。 */
    static byte[] idOf(byte[] raw) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(raw);
            return Arrays.copyOf(digest, ID_LENGTH);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 が利用できません", e);
        }
    }
}
