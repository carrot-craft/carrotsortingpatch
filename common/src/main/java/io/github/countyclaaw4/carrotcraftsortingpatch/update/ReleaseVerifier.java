package io.github.countyclaaw4.carrotcraftsortingpatch.update;

import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

/**
 * 配布物の署名（Ed25519・純粋な署名）を検証する。JDK の標準 API だけを使う。
 * <p>
 * 署名ファイル（拡張子は .sig。形式は次の3行）:
 * <pre>
 * carrotrecipelink-sig v1
 * keyid &lt;鍵IDを16桁の16進数で&gt;
 * &lt;署名の base64（64バイト）&gt;
 * </pre>
 * 鍵IDは公開鍵（生の32バイト）の SHA-256 の先頭8バイトで、{@link TrustedKeys} が計算する。
 * 検証に失敗したら、理由を問わず署名なしとして扱う（fail closed）。
 * </p>
 */
public final class ReleaseVerifier {

    static final String SIGNATURE_HEADER = "carrotrecipelink-sig v1";
    private static final String KEY_ID_PREFIX = "keyid ";
    private static final int SIGNATURE_LENGTH = 64;

    private ReleaseVerifier() {
    }

    /**
     * 署名者を返す。署名が信頼鍵のどれとも一致しない、または壊れている場合は空。
     *
     * @param file          検証対象のファイルの中身
     * @param signatureText 署名ファイルの中身
     * @param keys          信頼する公開鍵の一覧
     */
    public static Optional<TrustedKeys.TrustedKey> signerOf(
            byte[] file, String signatureText, List<TrustedKeys.TrustedKey> keys) {
        if (file == null || signatureText == null || keys == null) {
            return Optional.empty();
        }
        try {
            String[] lines = signatureText.trim().split("\\R");
            if (lines.length != 3 || !SIGNATURE_HEADER.equals(lines[0].trim())
                    || !lines[1].trim().startsWith(KEY_ID_PREFIX)) {
                return Optional.empty();
            }
            byte[] keyId = TrustedKeys.hexToBytes(lines[1].trim().substring(KEY_ID_PREFIX.length()).trim());
            byte[] signature = Base64.getDecoder().decode(lines[2].trim());
            if (signature.length != SIGNATURE_LENGTH) {
                return Optional.empty();
            }

            for (TrustedKeys.TrustedKey key : keys) {
                if (!Arrays.equals(key.id(), keyId)) {
                    continue;
                }
                return verify(toPublicKey(key.publicKey()), signature, file) ? Optional.of(key) : Optional.empty();
            }
            return Optional.empty();
        } catch (IllegalArgumentException | GeneralSecurityException e) {
            return Optional.empty();
        }
    }

    /**
     * 正しい署名があるか。現状は署名者1人（{@link TrustedKeys#REQUIRED_SIGNERS} = 1）で、
     * 署名ファイル1件を検証する。複数署名者にするときは、署名ファイルを増やしてここで数える。
     */
    public static boolean isTrusted(byte[] file, String signatureText, List<TrustedKeys.TrustedKey> keys) {
        return signerOf(file, signatureText, keys).isPresent();
    }

    private static boolean verify(PublicKey publicKey, byte[] signature, byte[] message)
            throws GeneralSecurityException {
        Signature verifier = Signature.getInstance("Ed25519");
        verifier.initVerify(publicKey);
        verifier.update(message);
        return verifier.verify(signature);
    }

    /** 生の32バイトの公開鍵を、X.509 の SubjectPublicKeyInfo に包んで PublicKey にする。 */
    static PublicKey toPublicKey(byte[] raw) throws GeneralSecurityException {
        byte[] encoded = new byte[TrustedKeys.X509_ED25519_PREFIX.length + raw.length];
        System.arraycopy(TrustedKeys.X509_ED25519_PREFIX, 0, encoded, 0, TrustedKeys.X509_ED25519_PREFIX.length);
        System.arraycopy(raw, 0, encoded, TrustedKeys.X509_ED25519_PREFIX.length, raw.length);
        return KeyFactory.getInstance("Ed25519").generatePublic(new X509EncodedKeySpec(encoded));
    }
}
