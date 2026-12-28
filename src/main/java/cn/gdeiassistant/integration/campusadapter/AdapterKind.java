package cn.gdeiassistant.integration.campusadapter;

public enum AdapterKind {
    ZFSOFT("zfsoft", "ZFSoft", "正方"),
    QIANGZHI("qiangzhi", "QiangZhi", "强智"),
    SUPWISDOM("supwisdom", "Supwisdom", "树维");

    public final String auth;
    public final String name;
    public final String label;

    AdapterKind(String auth, String name, String label) {
        this.auth = auth;
        this.name = name;
        this.label = label;
    }

    public static AdapterKind forAuth(String auth) {
        for (var kind : values()) {
            if (kind.auth.equals(auth)) return kind;
        }
        return null;
    }
}
