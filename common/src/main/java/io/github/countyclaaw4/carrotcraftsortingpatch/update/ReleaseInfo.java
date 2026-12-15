package io.github.countyclaaw4.carrotcraftsortingpatch.update;

/**
 * GitHub Releases の最新リリース情報を保持します。
 */
public final class ReleaseInfo {

    private final String tagName;
    private final String downloadUrl;
    private final String fileName;
    private final String checksumUrl;
    private final String body;
    private final String assetSignatureUrl;
    private final String checksumSignatureUrl;

    public ReleaseInfo(String tagName, String downloadUrl, String fileName) {
        this(tagName, downloadUrl, fileName, null, null);
    }

    public ReleaseInfo(String tagName, String downloadUrl, String fileName, String checksumUrl) {
        this(tagName, downloadUrl, fileName, checksumUrl, null);
    }

    public ReleaseInfo(String tagName, String downloadUrl, String fileName,
                       String checksumUrl, String body) {
        this(tagName, downloadUrl, fileName, checksumUrl, body, null, null);
    }

    /**
     * @param assetSignatureUrl    JAR の署名ファイル（.sig）の URL。無ければ null
     * @param checksumSignatureUrl SHA256SUMS.txt の署名ファイル（.sig）の URL。無ければ null
     */
    public ReleaseInfo(String tagName, String downloadUrl, String fileName,
                       String checksumUrl, String body,
                       String assetSignatureUrl, String checksumSignatureUrl) {
        this.tagName     = tagName;
        this.downloadUrl = downloadUrl;
        this.fileName    = fileName;
        this.checksumUrl = checksumUrl;
        this.body        = body;
        this.assetSignatureUrl = assetSignatureUrl;
        this.checksumSignatureUrl = checksumSignatureUrl;
    }

    public String getTagName()     { return tagName; }
    public String getDownloadUrl() { return downloadUrl; }
    public String getFileName()    { return fileName; }
    public String getChecksumUrl() { return checksumUrl; }

    public String getAssetSignatureUrl()    { return assetSignatureUrl; }
    public String getChecksumSignatureUrl() { return checksumSignatureUrl; }

    /** リリース本文（Markdown）。無い場合は null */
    public String getBody() { return body; }

    /**
     * 自動ダウンロードと入れ替えに必要な配布物がそろっているか。
     * JAR・チェックサム一覧と、それぞれの署名（.sig）がすべて必要。
     */
    public boolean canInstall() {
        return fileName != null && downloadUrl != null && checksumUrl != null
                && assetSignatureUrl != null && checksumSignatureUrl != null;
    }
}