package vexora.ui.theme;

public final class ThemeManager {
    public static final String VIOLET = "VEXORA Violet", RED = "VEXORA Red", DARK = "Dark", CUSTOM = "Custom";
    public static final String CLASSIC = "Classic", GLASS = "Liquid Glass";

    private ThemeManager() {}

    public static Theme resolve(String accentName, int custom, String surface, double opacity) {
        int accent = switch (accentName) {
            case RED -> 0xFFE0242F;
            case DARK -> 0xFF8A8A95;
            case CUSTOM -> custom;
            default -> 0xFF6C4CF1;
        };
        // Liquid Glass is translucency plus a light edge; background blur is not implemented.
        boolean glass = GLASS.equals(surface);
        double a = glass ? opacity * 0.62 : opacity;
        return new Theme(
                Theme.alpha(glass ? 0x2A2942 : 0x15141B, a),
                Theme.alpha(glass ? 0x454366 : 0x1D1C25, a),
                glass ? 0x48FFFFFF : Theme.alpha(0x2A2935, a),
                accent, 0xFFF2F1F7, 0xFF8D8BA0,
                glass ? 0x30FFFFFF : 0,
                glass ? 6 : 4);
    }
}
