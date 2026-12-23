package dev.luonarix.universaloptimize;

/**
 * Cờ tạm thời trên render thread để bỏ enchantment glint ở khoảng cách xa
 * mà không cần giữ ngữ cảnh entity trong các hàm static của ItemRenderer.
 */
public final class ClientRenderContext {
    private static boolean suppressItemGlint;
    private static boolean suppressArmorGlint;

    private ClientRenderContext() {
    }

    public static void setSuppressItemGlint(boolean value) {
        suppressItemGlint = value;
    }

    public static boolean isSuppressItemGlint() {
        return suppressItemGlint;
    }

    public static void setSuppressArmorGlint(boolean value) {
        suppressArmorGlint = value;
    }

    public static boolean isSuppressArmorGlint() {
        return suppressArmorGlint;
    }
}
