package io.github.countyclaaw4.carrotcraftsortingpatch.update;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReleaseVerifierTest {

    private static final byte[] FILE = "CarrotRecipeLink test jar".getBytes(StandardCharsets.UTF_8);

    private static KeyPair newKeyPair() throws Exception {
        return KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
    }

    /** 公開鍵ファイルの全文（テスト用）。 */
    private static String publicKeyFile(KeyPair keyPair) {
        return "carrotrecipelink-pub v1\n"
                + Base64.getEncoder().encodeToString(keyPair.getPublic().getEncoded()) + "\n";
    }

    private static TrustedKeys.TrustedKey trusted(KeyPair keyPair) {
        return TrustedKeys.parsePublicKeyFile(publicKeyFile(keyPair));
    }

    private static String keyIdHex(TrustedKeys.TrustedKey key) {
        return HexFormat.of().formatHex(key.id());
    }

    /** 署名ファイルの全文（テスト用）。 */
    private static String sign(KeyPair keyPair, byte[] file) throws Exception {
        Signature signer = Signature.getInstance("Ed25519");
        signer.initSign(keyPair.getPrivate());
        signer.update(file);
        byte[] signature = signer.sign();
        return "carrotrecipelink-sig v1\n"
                + "keyid " + keyIdHex(trusted(keyPair)) + "\n"
                + Base64.getEncoder().encodeToString(signature) + "\n";
    }

    @Test
    void validSignatureIsAccepted() throws Exception {
        KeyPair keyPair = newKeyPair();

        assertTrue(ReleaseVerifier.isTrusted(FILE, sign(keyPair, FILE), List.of(trusted(keyPair))));
    }

    @Test
    void changedFileIsRejected() throws Exception {
        KeyPair keyPair = newKeyPair();
        byte[] tampered = "CarrotRecipeLink evil jar".getBytes(StandardCharsets.UTF_8);

        assertFalse(ReleaseVerifier.isTrusted(tampered, sign(keyPair, FILE), List.of(trusted(keyPair))));
    }

    @Test
    void signatureFromAnUntrustedKeyIsRejected() throws Exception {
        KeyPair signer = newKeyPair();
        KeyPair trustedKeyPair = newKeyPair();

        assertFalse(ReleaseVerifier.isTrusted(FILE, sign(signer, FILE), List.of(trusted(trustedKeyPair))));
    }

    @Test
    void signatureWithAKeyIdOfAnotherKeyIsRejected() throws Exception {
        KeyPair signer = newKeyPair();
        KeyPair trustedKeyPair = newKeyPair();
        String signature = sign(signer, FILE).replace(keyIdHex(trusted(signer)), keyIdHex(trusted(trustedKeyPair)));

        assertFalse(ReleaseVerifier.isTrusted(FILE, signature, List.of(trusted(trustedKeyPair))));
    }

    @Test
    void noTrustedKeysMeansNothingIsTrusted() throws Exception {
        KeyPair keyPair = newKeyPair();

        assertFalse(ReleaseVerifier.isTrusted(FILE, sign(keyPair, FILE), List.of()));
    }

    @Test
    void missingOrMalformedSignatureIsRejected() throws Exception {
        KeyPair keyPair = newKeyPair();
        List<TrustedKeys.TrustedKey> keys = List.of(trusted(keyPair));
        String valid = sign(keyPair, FILE);

        assertFalse(ReleaseVerifier.isTrusted(FILE, null, keys));
        assertFalse(ReleaseVerifier.isTrusted(FILE, "", keys));
        assertFalse(ReleaseVerifier.isTrusted(FILE, "not a signature\n", keys));
        assertFalse(ReleaseVerifier.isTrusted(FILE, valid.replace("carrotrecipelink-sig v1", "other"), keys));
        assertFalse(ReleaseVerifier.isTrusted(FILE, valid + "extra line\n", keys));
        assertFalse(ReleaseVerifier.isTrusted(FILE, valid.replaceAll("[A-Za-z0-9+/=]{20}\\n$", "AAAA\n"), keys));
    }

    @Test
    void publicKeyFileIsParsed() throws Exception {
        KeyPair keyPair = newKeyPair();
        byte[] raw = Arrays.copyOfRange(keyPair.getPublic().getEncoded(), 12, 44);

        TrustedKeys.TrustedKey parsed = trusted(keyPair);

        assertArrayEquals(raw, parsed.publicKey());
        assertTrue(parsed.id().length == 8);
    }

    @Test
    void publicKeyFileWithWrongLengthOrHeaderIsRejected() {
        String shortKey = "carrotrecipelink-pub v1\n" + Base64.getEncoder().encodeToString(new byte[10]) + "\n";
        String wrongHeader = "untrusted comment: x\nMCowBQYDK2VwAyEA7P2wGvGUpYjkt4SIU7dmuLpcFs5nfemE6wPNIZanMNA=\n";

        assertThrows(IllegalArgumentException.class, () -> TrustedKeys.parsePublicKeyFile(shortKey));
        assertThrows(IllegalArgumentException.class, () -> TrustedKeys.parsePublicKeyFile(wrongHeader));
    }

    /**
     * OpenSSL（pkeyutl -rawin）で作った署名を検証できること。外部ツールとの互換性の確認。
     * 署名ファイルなどのテストデータがない環境ではスキップする。秘密鍵は使わない。
     */
    @Test
    void signatureMadeWithOpenSslIsAccepted() throws Exception {
        Optional<byte[]> fileFixture = resource("sample.jar");
        Optional<byte[]> signatureFixture = resource("sample.jar.sig");
        Optional<byte[]> reviewerFixture = resource("reviewer.pub");
        assumeTrue(fileFixture.isPresent() && signatureFixture.isPresent() && reviewerFixture.isPresent(),
                "OpenSSL 署名のテストデータがないためスキップします");

        byte[] file = fileFixture.orElseThrow();
        String signature = new String(signatureFixture.orElseThrow(), StandardCharsets.UTF_8);
        TrustedKeys.TrustedKey reviewer = TrustedKeys.parsePublicKeyFile(
                new String(reviewerFixture.orElseThrow(), StandardCharsets.UTF_8));

        assertTrue(ReleaseVerifier.isTrusted(file, signature, List.of(reviewer)));

        byte[] tampered = Arrays.copyOf(file, file.length);
        tampered[0] ^= 1;
        assertFalse(ReleaseVerifier.isTrusted(tampered, signature, List.of(reviewer)));
    }

    private static Optional<byte[]> resource(String name) throws IOException {
        InputStream in = ReleaseVerifierTest.class.getResourceAsStream("/release-signing/" + name);
        if (in == null) {
            return Optional.empty();
        }
        try (in) {
            return Optional.of(in.readAllBytes());
        }
    }
}
