package cloud.applicat.jlptpractice;

import static cloud.applicat.jlptpractice.Site.Route.*;

public final class SiteTest {
    private static void expect(Site.Route expected, String... urls) {
        for (String url : urls) {
            Site.Route actual = Site.route(url);
            if (actual != expected) {
                throw new AssertionError(url + " expected " + expected + ", got " + actual);
            }
        }
    }

    public static void main(String[] args) {
        expect(PRACTICE, Site.HOME, Site.ORIGIN + "/practice?level=N3#answer",
                "HTTPS://NEW-JLPT-PRATICE.APPLICAT.CLOUD:443/history");
        expect(BROWSER, "https://wohi.applicat.cloud/results?q=猫&lang=ja",
                Site.ORIGIN + ".example.org/", Site.ORIGIN + ":8443/");
        expect(EMAIL, "mailto:help@example.org");
        expect(BLOCK, null, "", "/practice", "https://", Site.ORIGIN + "@example.org/",
                "https://me@new-jlpt-pratice.applicat.cloud/", "http://new-jlpt-pratice.applicat.cloud/",
                "javascript:alert(1)", "file:///data/local", "intent://example.org/", "data:text/plain,x");
    }
}
