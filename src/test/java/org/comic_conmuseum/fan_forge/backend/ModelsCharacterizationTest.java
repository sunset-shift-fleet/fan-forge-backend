package org.comic_conmuseum.fan_forge.backend;

import org.comic_conmuseum.fan_forge.backend.endpoints.inputs.CommentCreation;
import org.comic_conmuseum.fan_forge.backend.endpoints.inputs.LoginParams;
import org.comic_conmuseum.fan_forge.backend.endpoints.responses.CommentView;
import org.comic_conmuseum.fan_forge.backend.endpoints.responses.ErrorResponse;
import org.comic_conmuseum.fan_forge.backend.endpoints.responses.ExhibitFull;
import org.comic_conmuseum.fan_forge.backend.endpoints.responses.Feed;
import org.comic_conmuseum.fan_forge.backend.endpoints.responses.SurveyAggregate;
import org.comic_conmuseum.fan_forge.backend.endpoints.responses.SurveyView;
import org.comic_conmuseum.fan_forge.backend.models.Artifact;
import org.comic_conmuseum.fan_forge.backend.models.Comment;
import org.comic_conmuseum.fan_forge.backend.models.Exhibit;
import org.comic_conmuseum.fan_forge.backend.models.Survey;
import org.comic_conmuseum.fan_forge.backend.models.User;
import org.junit.Test;

import java.time.Instant;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/** Characterizes models, request inputs and response views. */
public class ModelsCharacterizationTest {
    private static final Instant T = Instant.ofEpochSecond(1000);

    private static Artifact artifact() {
        return new Artifact(7, "at", "ad", true, "ac", T);
    }

    private static Exhibit exhibit(Artifact cover) {
        return new Exhibit(3, "t", "d", "au", T, new String[]{"a", "b"}, cover, true);
    }

    @Test
    public void artifactAccessorsAndSetters() {
        Artifact a = artifact();
        assertEquals(7, a.getId());
        assertEquals(7, a.getImage());
        assertEquals("at", a.getTitle());
        assertEquals("ad", a.getDescription());
        assertTrue(a.isCover());
        assertEquals("ac", a.getCreator());
        assertEquals(T, a.getCreated());
        a.setId(9);
        a.setTitle("x");
        a.setDescription("y");
        a.setCover(false);
        a.setCreator("z");
        a.setCreated(Instant.EPOCH);
        assertEquals(9, a.getImage());
        assertEquals("x", a.getTitle());
        assertEquals("y", a.getDescription());
        assertFalse(a.isCover());
        assertEquals("z", a.getCreator());
        assertEquals(Instant.EPOCH, a.getCreated());
    }

    @Test
    public void exhibitAccessorsAndSetters() {
        Artifact cover = artifact();
        Exhibit e = exhibit(cover);
        assertEquals(3, e.getId());
        assertEquals("t", e.getTitle());
        assertEquals("d", e.getDescription());
        assertEquals("au", e.getAuthor());
        assertEquals(T, e.getCreated());
        assertArrayEquals(new String[]{"a", "b"}, e.getTags());
        assertSame(cover, e.getCover());
        assertTrue(e.isFeatured());
        e.setId(4);
        e.setTitle("t2");
        e.setDescription("d2");
        e.setAuthor("au2");
        e.setCreated(Instant.EPOCH);
        e.setTags(new String[0]);
        e.setCover(null);
        assertEquals(4, e.getId());
        assertEquals("t2", e.getTitle());
        assertEquals("d2", e.getDescription());
        assertEquals("au2", e.getAuthor());
        assertEquals(Instant.EPOCH, e.getCreated());
        assertEquals(0, e.getTags().length);
        assertNull(e.getCover());
    }

    @Test
    public void commentAccessorsAndSetters() {
        Comment c = new Comment(1, "txt", "me", null, T);
        assertEquals(1, c.getId());
        assertEquals("txt", c.getText());
        assertEquals("me", c.getAuthor());
        assertNull(c.getReply());
        assertEquals(T, c.getCreated());
        c.setId(2);
        c.setText("t2");
        c.setAuthor("you");
        c.setReply(5L);
        c.setCreated(Instant.EPOCH);
        assertEquals(2, c.getId());
        assertEquals("t2", c.getText());
        assertEquals("you", c.getAuthor());
        assertEquals(Long.valueOf(5), c.getReply());
        assertEquals(Instant.EPOCH, c.getCreated());
    }

    @Test
    public void surveyPopulationNames() {
        assertEquals(5, Survey.Population.values().length);
        assertEquals("male", Survey.Population.MALE.display());
        assertEquals("pop_male", Survey.Population.MALE.column());
        assertEquals(":pop_teenagers", Survey.Population.TEENAGERS.sqlParam());
        assertEquals(Survey.Population.KIDS, Survey.Population.valueOf("KIDS"));
    }

    @Test
    public void surveyFieldsAndView() {
        Map<String, Boolean> pops = new HashMap<>();
        pops.put("male", true);
        Survey s = new Survey(3, pops, 9, "sup");
        assertEquals("sup", s.supporter);
        assertEquals(3, s.visits);
        assertEquals(9, s.rating);
        SurveyView v = new SurveyView(s);
        assertEquals(3, v.visits);
        assertEquals(9, v.rating);
        assertSame(pops, v.populations);
    }

    @Test
    public void surveyAggregateHoldsValues() {
        double[] visits = {1.5, 2};
        Map<String, Float> m = Collections.singletonMap("male", 0.5f);
        SurveyAggregate a = new SurveyAggregate(4, -20, visits, m);
        assertEquals(4, a.total);
        assertEquals(-20, a.nps);
        assertSame(visits, a.visitsExpected);
        assertSame(m, a.populationsExpected);
    }

    @Test
    public void userAuthorities() {
        User u = new User("5", "name", "tok", false);
        assertEquals("5", u.getId());
        assertEquals("name", u.getUsername());
        assertEquals("tok", u.getPassword());
        assertFalse(u.isAdmin());
        assertFalse(u.isAnonymous());
        assertEquals(1, u.getAuthorities().size());
        assertEquals("ROLE_USER", u.getAuthorities().iterator().next().getAuthority());
        assertTrue(u.isAccountNonExpired());
        assertTrue(u.isAccountNonLocked());
        assertTrue(u.isCredentialsNonExpired());
        assertTrue(u.isEnabled());
    }

    @Test
    public void adminUserAuthoritiesInOrder() {
        User u = new User("1", "root", "t", true);
        assertTrue(u.isAdmin());
        Object[] auths = u.getAuthorities().stream().map(a -> a.getAuthority()).toArray();
        assertArrayEquals(new Object[]{"ROLE_ADMIN", "ROLE_USER"}, auths);
    }

    @Test
    public void userToStringHidesToken() {
        assertEquals("User(5, name, *, false)", new User("5", "name", "tok", false).toString());
        assertEquals("User(0, null, *, false)", User.ANONYMOUS.toString());
    }

    @Test
    public void anonymousUser() {
        assertTrue(User.ANONYMOUS.isAnonymous());
        assertEquals("0", User.ANONYMOUS.getId());
        assertNull(User.ANONYMOUS.getUsername());
        assertNull(User.ANONYMOUS.getPassword());
    }

    @Test
    public void commentCreationBuildUsesAuthorIdAndZeroId() {
        CommentCreation cc = new CommentCreation();
        cc.setText("hi");
        cc.setReply(4L);
        cc.setParent(8L);
        assertEquals("hi", cc.getText());
        assertEquals(Long.valueOf(4), cc.getReply());
        assertEquals(Long.valueOf(8), cc.getParent());
        Comment c = cc.build(new User("42", "n", "t", false));
        assertEquals(0, c.getId());
        assertEquals("hi", c.getText());
        assertEquals("42", c.getAuthor());
        assertEquals(Long.valueOf(4), c.getReply());
    }

    @Test
    public void loginParamsZeroPassword() {
        LoginParams p = new LoginParams();
        p.setUsername("u");
        p.setPassword(new char[]{'a', 'b'});
        assertEquals("u", p.getUsername());
        p.zeroPassword();
        assertArrayEquals(new char[]{0, 0}, p.getPassword());
    }

    @Test(expected = NullPointerException.class)
    public void loginParamsZeroPasswordWithoutPasswordThrows() {
        new LoginParams().zeroPassword();
    }

    @Test
    public void errorResponseWithoutMdc() {
        ErrorResponse r = new ErrorResponse("bad", "fixit");
        assertEquals("bad", r.getError());
        assertEquals("fixit", r.getFix());
        assertNull(r.getCode());
    }

    @Test
    public void commentView() {
        CommentView v = new CommentView(new Comment(1, "t", "a", 2L, T));
        assertEquals(1, v.id);
        assertEquals("t", v.text);
        assertEquals("a", v.author);
        assertEquals(Long.valueOf(2), v.reply);
        assertEquals(T, v.created);
    }

    @Test
    public void feedEntryWithCover() {
        Feed.Entry e = new Feed.Entry(exhibit(artifact()), 5, 6, Boolean.TRUE);
        assertEquals(3, e.id);
        assertEquals("t", e.title);
        assertEquals("d", e.description);
        assertEquals(5, e.supporters);
        assertEquals(6, e.comments);
        assertEquals(Boolean.TRUE, e.supported);
        assertTrue(e.featured);
        assertEquals("at", e.cover.title);
        assertEquals("ad", e.cover.description);
        assertEquals(7, e.cover.image);
        assertEquals("ac", e.cover.creator);
    }

    @Test
    public void feedEntryWithoutCover() {
        Feed.Entry e = new Feed.Entry(exhibit(null), 0, 0, null);
        assertNull(e.cover);
        assertNull(e.supported);
    }

    @Test
    public void feedHoldsValues() {
        Feed.Entry e = new Feed.Entry(exhibit(null), 0, 0, null);
        Feed f = new Feed(10, 25, 99, Arrays.asList(e));
        assertEquals(10, f.startIdx);
        assertEquals(25, f.pageSize);
        assertEquals(99, f.count);
        assertSame(e, f.exhibits.get(0));
    }

    @Test
    public void exhibitFullCopiesData() {
        ExhibitFull f = new ExhibitFull(exhibit(artifact()), 2, null,
                Arrays.asList(artifact()),
                Arrays.asList(new Comment(1, "t", "a", null, T)));
        assertEquals("au", f.author);
        assertEquals(T, f.created);
        assertArrayEquals(new String[]{"a", "b"}, f.tags);
        assertEquals(2, f.supporters);
        // ExhibitFull.comments (a List) shadows Feed.Entry.comments (a long)
        assertEquals(0L, ((Feed.Entry) f).comments);
        assertNull(f.supported);
        assertEquals(1, f.artifacts.size());
        ExhibitFull.Image img = f.artifacts.get(0);
        assertEquals(7, img.id);
        assertTrue(img.cover);
        assertEquals("ac", img.creator);
        assertEquals(T, img.created);
        assertEquals("at", img.title);
        assertEquals(1, f.comments.size());
        assertEquals("t", f.comments.get(0).text);
    }
}
