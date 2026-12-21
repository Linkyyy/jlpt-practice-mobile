package cloud.applicat.jlptpractice;

import java.net.URI;
import java.util.Locale;

/** Only the practice site's HTTPS origin can be loaded in an app WebView. */
final class Site {
    static final String ORIGIN = "https://new-jlpt-pratice.applicat.cloud";
    static final String HOME = ORIGIN + "/";

    enum Route { PRACTICE, BROWSER, EMAIL, BLOCK }

    static Route route(String address) {
        if (address == null) return Route.BLOCK;
        try {
            URI url = URI.create(address);
            if ("mailto".equalsIgnoreCase(url.getScheme())) return Route.EMAIL;
            if (!"https".equalsIgnoreCase(url.getScheme()) || url.getHost() == null
                    || url.getRawUserInfo() != null) return Route.BLOCK;
            String authority = url.getRawAuthority().toLowerCase(Locale.ROOT);
            if (ORIGIN.equals("https://" + authority) || (ORIGIN + ":443").equals("https://" + authority))
                return Route.PRACTICE;
            return Route.BROWSER;
        } catch (IllegalArgumentException ignored) {
            return Route.BLOCK;
        }
    }

    private Site() {}
}
