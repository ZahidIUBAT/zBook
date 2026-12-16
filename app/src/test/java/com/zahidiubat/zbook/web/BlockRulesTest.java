package com.zahidiubat.zbook.web;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

/**
 * The filter decides whether a request dies, so its rules are tested rather than
 * eyeballed. The cases that matter are the ones that would be silent in
 * production: a look-alike host, a page that blocks itself, and an upload that
 * gets caught by an ad rule.
 */
public class BlockRulesTest {

    private static final List<BlockRules.Rule> RULES = BlockRules.parse(Arrays.asList(
            "! a comment",
            "# another comment",
            "",
            "||facebook.com/tr",
            "||www.facebook.com/ajax/bz",
            "||www.facebook.com/ajax/logging",
            "||pixel.facebook.com^",
            "||analytics.facebook.com^",
            "this line is not a rule"));

    @Test
    public void parsesTheTwoRuleShapesAndIgnoresTheRest() {
        assertEquals(5, RULES.size());
        assertEquals("facebook.com", RULES.get(0).host);
        assertEquals("/tr", RULES.get(0).path);
        assertEquals("www.facebook.com", RULES.get(1).host);
        assertEquals("/ajax/bz", RULES.get(1).path);
        assertEquals("pixel.facebook.com", RULES.get(3).host);
        assertNull(RULES.get(3).path);
    }

    @Test
    public void aPathRuleCoversTheApexAndEverySubdomain() {
        assertTrue(BlockRules.blocks(RULES, "facebook.com", "/tr", false));
        assertTrue(BlockRules.blocks(RULES, "www.facebook.com", "/tr", false));
        assertTrue(BlockRules.blocks(RULES, "m.facebook.com", "/tr", false));
    }

    @Test
    public void aLookAlikeHostIsNotAFacebookHost() {
        assertFalse(BlockRules.blocks(RULES, "notfacebook.com", "/tr", false));
        assertFalse(BlockRules.blocks(RULES, "facebook.com.evil.example", "/tr", false));
    }

    @Test
    public void aPlainHostRuleCoversItsSubdomains() {
        assertTrue(BlockRules.blocks(RULES, "pixel.facebook.com", "/anything", false));
        assertTrue(BlockRules.blocks(RULES, "a.pixel.facebook.com", "/", false));
        assertFalse(BlockRules.blocks(RULES, "www.facebook.com", "/", false));
    }

    @Test
    public void thePageItselfIsNeverBlocked() {
        assertFalse(BlockRules.blocks(RULES, "www.facebook.com", "/tr", true));
    }

    @Test
    public void uploadsAndTheComposerAlwaysGetThrough() {
        assertFalse(BlockRules.blocks(RULES, "www.facebook.com", "/media/upload", false));
        assertFalse(BlockRules.blocks(RULES, "www.facebook.com", "/upload/photo", false));
        assertFalse(BlockRules.blocks(RULES, "www.facebook.com", "/composer/story", false));
        assertFalse(BlockRules.blocks(RULES, "www.facebook.com", "/graphql", false));
        assertFalse(BlockRules.blocks(RULES, "www.facebook.com", "/ajax/feed/composer", false));
    }

    @Test
    public void loggingStaysBlockedEvenThoughItLivesUnderAjax() {
        assertTrue(BlockRules.blocks(RULES, "www.facebook.com", "/ajax/bz", false));
        assertTrue(BlockRules.blocks(RULES, "www.facebook.com", "/ajax/logging", false));
        assertTrue(BlockRules.blocks(RULES, "www.facebook.com", "/tr", false));
    }

    @Test
    public void nothingIsBlockedWithoutRules() {
        assertFalse(BlockRules.blocks(null, "www.facebook.com", "/tr", false));
        assertFalse(BlockRules.blocks(BlockRules.parse(null), "www.facebook.com", "/tr", false));
        List<BlockRules.Rule> empty = BlockRules.parse(Arrays.asList());
        assertFalse(BlockRules.blocks(empty, "www.facebook.com", "/tr", false));
    }

    @Test
    public void aRequestWithoutAHostOrPathIsLeftAlone() {
        assertFalse(BlockRules.blocks(RULES, null, "/tr", false));
        assertFalse(BlockRules.blocks(RULES, "", "/tr", false));
        // A missing path is "/" — it must not match a path rule by accident.
        assertFalse(BlockRules.blocks(RULES, "www.facebook.com", null, false));
        assertTrue(BlockRules.blocks(RULES, "pixel.facebook.com", null, false));
    }
}
