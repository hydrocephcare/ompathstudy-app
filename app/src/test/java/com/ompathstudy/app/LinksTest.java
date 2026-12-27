package com.ompathstudy.app;

import static org.junit.Assert.*;
import org.junit.Test;

public class LinksTest {
    private static final String HOME = Links.SITE + "/";
    private static void goes(Links.Where to, String url, String from) { assertEquals(url, to, Links.where(url, from)); }

    @Test public void ourPagesStay() { goes(Links.Where.APP, HOME + "blog/x?a=1|2", HOME); goes(Links.Where.APP, "https://ompathstudy.com/blog", HOME); }
    @Test public void lookalikesLeave() {
        goes(Links.Where.BROWSER, "https://www.ompathstudy.com.evil.example/", HOME);
        goes(Links.Where.BROWSER, "https://www.ompathstudy.com@evil.example/", HOME);
        goes(Links.Where.BROWSER, "https://ompathstudy.com.evil.example/", HOME);
        assertFalse(Links.ours("http://www.ompathstudy.com/"));
    }
    @Test public void googleSignInUsesTheBrowser() { goes(Links.Where.BROWSER, "https://ep-x.neonauth.c-9.us-east-2.aws.neon.tech/neondb/auth/sign-in/social/init?token=1", HOME + "login"); }
    @Test public void paymentStaysAndReturns() {
        goes(Links.Where.APP, "https://checkout.paystack.com/abc", HOME);
        goes(Links.Where.APP, "https://bank.example/3ds", "https://checkout.paystack.com/abc");
        goes(Links.Where.APP, HOME + "pay?reference=1", "https://checkout.paystack.com/abc");
    }
    @Test public void otherApps() { goes(Links.Where.OTHER_APP, "https://wa.me/?text=hi", HOME); goes(Links.Where.OTHER_APP, "mailto:a@b.c", HOME); }
    @Test public void dangerousAddressesAreBlocked() { goes(Links.Where.BLOCKED, "javascript:alert(1)", HOME); goes(Links.Where.BLOCKED, "file:///data", HOME); goes(Links.Where.BLOCKED, "content://x", HOME); }
    @Test public void fileNames() {
        assertEquals("etc passwd", Links.safeName("../../etc/passwd"));
        assertEquals("ompathstudy-file", Links.safeName("..."));
        String longName = Links.safeName("a".repeat(300) + ".pdf");
        assertEquals(100, longName.length()); assertTrue(longName.endsWith(".pdf"));
    }
}
