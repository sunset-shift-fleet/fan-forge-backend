package org.comic_conmuseum.fan_forge.backend;

import org.comic_conmuseum.fan_forge.backend.endpoints.inputs.ArtifactCreation;
import org.comic_conmuseum.fan_forge.backend.endpoints.inputs.ExhibitCreation;
import org.comic_conmuseum.fan_forge.backend.endpoints.inputs.SurveyCreation;
import org.comic_conmuseum.fan_forge.backend.models.Artifact;
import org.comic_conmuseum.fan_forge.backend.models.Comment;
import org.comic_conmuseum.fan_forge.backend.models.Exhibit;
import org.comic_conmuseum.fan_forge.backend.models.Survey;
import org.comic_conmuseum.fan_forge.backend.models.User;
import org.junit.Test;

import java.sql.Array;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Collections;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Characterizes ResultSet-based constructors and creation inputs. */
public class ResultSetAndInputsCharacterizationTest {
    private static final Instant T = Instant.ofEpochSecond(2000);

    @Test
    public void artifactFromResultSet() throws Exception {
        ResultSet rs = mock(ResultSet.class);
        when(rs.getLong("aid")).thenReturn(11L);
        when(rs.getString("title")).thenReturn("t");
        when(rs.getString("description")).thenReturn("d");
        when(rs.getBoolean("cover")).thenReturn(false);
        when(rs.getString("creator")).thenReturn("c");
        when(rs.getTimestamp("created")).thenReturn(Timestamp.from(T));
        Artifact a = new Artifact(rs, 0);
        assertEquals(11, a.getId());
        assertEquals("t", a.getTitle());
        assertEquals("d", a.getDescription());
        assertFalse(a.isCover());
        assertEquals("c", a.getCreator());
        assertEquals(T, a.getCreated());
    }

    private static ResultSet exhibitRs(String coverTitle) throws Exception {
        ResultSet rs = mock(ResultSet.class);
        Array tags = mock(Array.class);
        when(tags.getArray()).thenReturn(new String[]{"x", "y"});
        when(rs.getInt("eid")).thenReturn(5);
        when(rs.getString("title")).thenReturn("et");
        when(rs.getString("description")).thenReturn("ed");
        when(rs.getString("author")).thenReturn("ea");
        when(rs.getTimestamp("created")).thenReturn(Timestamp.from(T));
        when(rs.getArray("tags")).thenReturn(tags);
        when(rs.getBoolean("featured")).thenReturn(true);
        when(rs.getString("atitle")).thenReturn(coverTitle);
        when(rs.getLong("aid")).thenReturn(8L);
        when(rs.getString("adesc")).thenReturn("adesc");
        when(rs.getString("acreator")).thenReturn("acr");
        when(rs.getTimestamp("acreated")).thenReturn(Timestamp.from(T.plusSeconds(1)));
        return rs;
    }

    @Test
    public void exhibitFromResultSetWithCover() throws Exception {
        Exhibit e = new Exhibit(exhibitRs("atitle"), 0);
        assertEquals(5, e.getId());
        assertEquals("et", e.getTitle());
        assertEquals("ed", e.getDescription());
        assertEquals("ea", e.getAuthor());
        assertEquals(T, e.getCreated());
        assertArrayEquals(new String[]{"x", "y"}, e.getTags());
        assertTrue(e.isFeatured());
        Artifact c = e.getCover();
        assertNotNull(c);
        assertEquals(8, c.getId());
        assertEquals("atitle", c.getTitle());
        assertEquals("adesc", c.getDescription());
        assertTrue(c.isCover());
        assertEquals("acr", c.getCreator());
        assertEquals(T.plusSeconds(1), c.getCreated());
    }

    @Test
    public void exhibitFromResultSetWithoutCover() throws Exception {
        assertNull(new Exhibit(exhibitRs(null), 0).getCover());
    }

    @Test
    public void commentFromResultSetWithAndWithoutReply() throws Exception {
        ResultSet rs = mock(ResultSet.class);
        when(rs.getLong("cid")).thenReturn(3L);
        when(rs.getString("text")).thenReturn("hello");
        when(rs.getString("author")).thenReturn("au");
        when(rs.getTimestamp("created")).thenReturn(Timestamp.from(T));
        when(rs.getObject("reply")).thenReturn(null);
        Comment c = new Comment(rs, 0);
        assertEquals(3, c.getId());
        assertEquals("hello", c.getText());
        assertEquals("au", c.getAuthor());
        assertNull(c.getReply());
        assertEquals(T, c.getCreated());

        when(rs.getObject("reply")).thenReturn(1L);
        when(rs.getLong("reply")).thenReturn(9L);
        assertEquals(Long.valueOf(9), new Comment(rs, 0).getReply());
    }

    @Test
    public void surveyFromResultSet() throws Exception {
        ResultSet rs = mock(ResultSet.class);
        when(rs.getString("supporter")).thenReturn("s");
        when(rs.getInt("visits")).thenReturn(2);
        when(rs.getInt("rating")).thenReturn(7);
        // Survey(ResultSet, int) concatenates the enum itself ("pop_MALE"), not Population.column()
        // ("pop_male"); recorded as-is.
        when(rs.getBoolean("pop_MALE")).thenReturn(true);
        when(rs.getBoolean("pop_KIDS")).thenReturn(true);
        Survey s = new Survey(rs, 0);
        assertEquals("s", s.supporter);
        assertEquals(2, s.visits);
        assertEquals(7, s.rating);
        assertEquals(5, s.populations.size());
        assertEquals(Boolean.TRUE, s.populations.get("male"));
        assertEquals(Boolean.FALSE, s.populations.get("female"));
        assertEquals(Boolean.TRUE, s.populations.get("kids"));
        assertEquals(Boolean.FALSE, s.populations.get("teenagers"));
        assertEquals(Boolean.FALSE, s.populations.get("adults"));
    }

    @Test
    public void artifactCreationBuild() {
        ArtifactCreation ac = new ArtifactCreation();
        ac.setTitle("t");
        ac.setDescription("d");
        ac.setImage("img");
        ac.setParent(2L);
        ac.setCover(true);
        assertNull(ac.getId());
        assertEquals("img", ac.getImage());
        assertEquals(Long.valueOf(2), ac.getParent());
        assertTrue(ac.isCover());
        Artifact a = ac.build(new User("12", "n", "t", false));
        assertEquals(0, a.getId());
        assertEquals("t", a.getTitle());
        assertEquals("d", a.getDescription());
        assertTrue(a.isCover());
        assertEquals("12", a.getCreator());
        assertNotNull(a.getCreated());

        ac.setId(44L);
        assertEquals(Long.valueOf(44), ac.getId());
        assertEquals(44, ac.build(User.ANONYMOUS).getId());
    }

    @Test
    public void exhibitCreationBuild() {
        ExhibitCreation ec = new ExhibitCreation();
        ArtifactCreation[] arts = {new ArtifactCreation()};
        ec.setTitle("t");
        ec.setDescription("d");
        ec.setTags(new String[]{"a"});
        ec.setCover(1);
        ec.setArtifacts(arts);
        assertEquals(1, ec.getCover());
        assertEquals(arts, ec.getArtifacts());
        assertEquals("t", ec.getTitle());
        assertEquals("d", ec.getDescription());
        Exhibit e = ec.build(new User("9", "n", "t", false));
        assertEquals(-1, e.getId());
        assertEquals("9", e.getAuthor());
        assertArrayEquals(new String[]{"a"}, e.getTags());
        assertNull(e.getCover());
        assertFalse(e.isFeatured());
        assertNotNull(e.getCreated());
    }

    @Test
    public void surveyCreationBuild() {
        SurveyCreation sc = new SurveyCreation();
        sc.setVisits(3);
        sc.setRating(4);
        sc.setPopulations(Collections.singletonMap("male", true));
        assertEquals(Integer.valueOf(3), sc.getVisits());
        assertEquals(Integer.valueOf(4), sc.getRating());
        assertEquals(1, sc.getPopulations().size());
        Survey s = sc.build(new User("6", "n", "t", false));
        assertEquals(3, s.visits);
        assertEquals(4, s.rating);
        assertEquals("6", s.supporter);
    }

    @Test(expected = NullPointerException.class)
    public void surveyCreationBuildWithoutVisitsThrowsOnUnboxing() {
        new SurveyCreation().build(User.ANONYMOUS);
    }
}
