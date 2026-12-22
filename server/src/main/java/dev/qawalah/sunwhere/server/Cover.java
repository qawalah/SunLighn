package dev.qawalah.sunwhere.server;

import java.util.Random;

/** The drawn cover of a guide with no photo (0.11): the sky in the moment's light, the body at its height, a low skyline. Decoration. */
final class Cover {
    private Cover() {}

    /** The sky's three colours, top to horizon, for a body at this height. */
    static String[] sky(boolean moon, double alt) {
        if (moon) return new String[]{"#141A33", "#2C3057", "#6A5A86"};
        if (alt < -1) return new String[]{"#1D2747", "#4B4A74", "#B0705F"};
        if (alt <= 7) return new String[]{"#4C5F8C", "#C9826A", "#F2BE7C"};
        if (alt <= 20) return new String[]{"#5C86B8", "#A9C0CF", "#F0DDB4"};
        return new String[]{"#4D86C2", "#8FB8DB", "#D9E6EA"};
    }

    static String svg(String seed, boolean moon, double alt) {
        Random r = new Random(seed.hashCode() * 31L + 7);
        String id = "k" + Integer.toHexString(seed.hashCode());
        String[] c = sky(moon, alt);
        double x = 120 + r.nextInt(160), y = 214 - Math.max(-1, Math.min(alt, 45)) * 3.6;
        StringBuilder b = new StringBuilder("<svg class=\"pic\" viewBox=\"0 0 400 300\" aria-hidden=\"true\" focusable=\"false\"><defs><linearGradient id=\"").append(id)
                .append("\" x2=\"0\" y2=\"1\">");
        for (int i = 0; i < 3; i++) b.append("<stop offset=\"").append(i == 0 ? "0" : i == 1 ? ".5" : ".76").append("\" stop-color=\"").append(c[i]).append("\"/>");
        b.append("</linearGradient></defs><path fill=\"url(#").append(id).append(")\" d=\"M0 0h400v300H0z\"/>");
        b.append("<circle cx=\"").append(Plan.n(x)).append("\" cy=\"").append(Plan.n(y)).append("\" r=\"46\" fill=\"").append(moon ? "#C9C2EE" : "#FFE3A8").append("\" opacity=\".22\"/>");
        b.append("<circle cx=\"").append(Plan.n(x)).append("\" cy=\"").append(Plan.n(y)).append("\" r=\"24\" fill=\"").append(moon ? "#EFECFA" : "#FFD98A").append("\"/>");
        b.append("<path fill=\"").append(moon ? "#12152A" : "#2A2634").append("\" d=\"M0 300V").append(skyline(r)).append("V300z\"/>");
        double tw = 9;                                                           // the subject, under the body
        b.append("<path fill=\"").append(moon ? "#0B0D1C" : "#1A1722").append("\" d=\"M").append(Plan.n(x - tw)).append(" 300V214L").append(Plan.n(x)).append(' ')
                .append(Plan.n(Math.min(196, Math.max(150, y + 20)))).append('L').append(Plan.n(x + tw)).append(" 214V300z\"/>");
        return b.append("</svg>").toString();
    }

    private static String skyline(Random r) {
        StringBuilder b = new StringBuilder();
        int x = 0;
        b.append(230);
        while (x < 400) {
            x = Math.min(400, x + 18 + r.nextInt(34));
            b.append('H').append(x);
            if (x < 400) b.append('V').append(206 + r.nextInt(38));
        }
        return b.toString();
    }
}
