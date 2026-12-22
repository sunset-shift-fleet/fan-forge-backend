package org.comic_conmuseum.fan_forge.backend;

import org.comic_conmuseum.fan_forge.backend.config.BearerTokenAuthenticationProvider;
import org.comic_conmuseum.fan_forge.backend.endpoints.CommentEndpoints;
import org.comic_conmuseum.fan_forge.backend.endpoints.SupportEndpoints;
import org.comic_conmuseum.fan_forge.backend.endpoints.inputs.ArtifactCreation;
import org.comic_conmuseum.fan_forge.backend.endpoints.inputs.CommentCreation;
import org.comic_conmuseum.fan_forge.backend.endpoints.inputs.ExhibitCreation;
import org.comic_conmuseum.fan_forge.backend.endpoints.inputs.SurveyCreation;
import org.comic_conmuseum.fan_forge.backend.endpoints.responses.CommentView;
import org.comic_conmuseum.fan_forge.backend.models.Artifact;
import org.comic_conmuseum.fan_forge.backend.models.Comment;
import org.comic_conmuseum.fan_forge.backend.models.Exhibit;
import org.comic_conmuseum.fan_forge.backend.models.User;
import org.comic_conmuseum.fan_forge.backend.persistence.ExhibitQueryBean;
import org.comic_conmuseum.fan_forge.backend.persistence.SupportQueryBean;
import org.comic_conmuseum.fan_forge.backend.persistence.TransactionWrapper;
import org.junit.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.DefaultTransactionStatus;

import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Characterizes the transaction wrapper, auth provider, feed types, comment/support endpoints and creation inputs. */
public class PersistenceAndEndpointsCharacterizationTest {
    private final User user = new User("u1", "bob", "tok", false);

    // ---- TransactionWrapper ----

    /** A transaction manager that touches no database and counts commits and rollbacks. */
    private static class FakeTm extends DataSourceTransactionManager {
        int commits;
        int rollbacks;
        int begins;

        FakeTm() { setDataSource(mock(javax.sql.DataSource.class)); }

        @Override protected Object doGetTransaction() {
            return new org.springframework.transaction.support.SmartTransactionObject() {
                @Override public boolean isRollbackOnly() { return false; }
                @Override public void flush() { }
            };
        }
        @Override protected boolean isExistingTransaction(Object tx) { return false; }
        @Override protected void doCleanupAfterCompletion(Object tx) { }
        @Override protected void doBegin(Object tx, TransactionDefinition def) { begins++; }
        @Override protected void doCommit(DefaultTransactionStatus status) { commits++; }
        @Override protected void doRollback(DefaultTransactionStatus status) { rollbacks++; }
    }

    @org.junit.After
    public void clearTxSync() {
        if (org.springframework.transaction.support.TransactionSynchronizationManager.isSynchronizationActive()) {
            org.springframework.transaction.support.TransactionSynchronizationManager.clear();
        }
    }

    @Test
    public void transactionCommitThenClose() {
        FakeTm tm = new FakeTm();
        TransactionWrapper w = new TransactionWrapper(tm);
        assertSame(tm, w.getTransactionManager());
        TransactionWrapper.Transaction t = w.start();
        assertEquals(1, tm.begins);
        assertFalse(t.isCompleted());
        t.commit();
        assertTrue(t.isCompleted());
        t.close();
        assertEquals(1, tm.commits);
        assertEquals(0, tm.rollbacks);
    }

    @Test
    public void transactionClosedWithoutCompletionRollsBack() {
        FakeTm tm = new FakeTm();
        TransactionWrapper.Transaction t = new TransactionWrapper(tm).start();
        t.close();
        assertEquals(1, tm.rollbacks);
        assertEquals(0, tm.commits);
        assertTrue(t.isCompleted());
    }

    @Test
    public void transactionExplicitRollback() {
        FakeTm tm = new FakeTm();
        TransactionWrapper.Transaction t = new TransactionWrapper(tm).start();
        t.rollback();
        assertTrue(t.isCompleted());
        t.close();
        assertEquals(1, tm.rollbacks);
    }

    // ---- BearerTokenAuthenticationProvider ----

    @Test
    public void providerAuthenticatesTokenAsUser() {
        BearerTokenAuthenticationProvider p = new BearerTokenAuthenticationProvider();
        UsernamePasswordAuthenticationToken in = new UsernamePasswordAuthenticationToken("alice", "tok");
        UserDetails d = (UserDetails) p.authenticate(in).getPrincipal();
        assertTrue(d instanceof User);
        assertEquals("alice", ((User) d).getId());
        assertEquals("tok", d.getPassword());
        assertFalse(((User) d).isAdmin());
    }

    @Test
    public void providerAdminByUsernameSubstring() {
        BearerTokenAuthenticationProvider p = new BearerTokenAuthenticationProvider();
        UserDetails d = (UserDetails) p.authenticate(new UsernamePasswordAuthenticationToken("superadmin", "t")).getPrincipal();
        assertTrue(((User) d).isAdmin());
    }

    @Test
    public void providerNullCredentialsIsAnonymous() {
        BearerTokenAuthenticationProvider p = new BearerTokenAuthenticationProvider();
        UserDetails d = (UserDetails) p.authenticate(new UsernamePasswordAuthenticationToken(null, null)).getPrincipal();
        assertSame(User.ANONYMOUS, d);
    }

    // ---- FeedType ----

    @Test
    public void feedTypeParse() {
        assertSame(ExhibitQueryBean.FeedType.recent, ExhibitQueryBean.FeedType.parse("recent"));
        assertSame(ExhibitQueryBean.FeedType.popular, ExhibitQueryBean.FeedType.parse("popular"));
        assertNull(ExhibitQueryBean.FeedType.parse("Recent"));
        assertNull(ExhibitQueryBean.FeedType.parse("nope"));
        assertEquals(50, ExhibitQueryBean.MAX_PAGE_SIZE);
        assertEquals(2, ExhibitQueryBean.FeedType.values().length);
    }

    // ---- creation inputs ----

    @Test
    public void artifactCreationBuild() {
        ArtifactCreation a = new ArtifactCreation();
        a.setTitle("t");
        a.setDescription("d");
        a.setCover(true);
        Artifact built = a.build(user);
        assertEquals(0, built.getId());
        assertEquals("t", built.getTitle());
        assertEquals("d", built.getDescription());
        assertTrue(built.isCover());
        assertNotNull(built.getCreated());
        a.setId(9L);
        assertEquals(9, a.build(user).getId());
    }

    @Test
    public void exhibitCreationBuild() {
        ExhibitCreation e = new ExhibitCreation();
        e.setTitle("t");
        e.setDescription("d");
        e.setTags(new String[]{"x"});
        e.setCover(2);
        Exhibit built = e.build(user);
        assertEquals(-1, built.getId());
        assertEquals("t", built.getTitle());
        assertEquals("d", built.getDescription());
        assertEquals(2, e.getCover());
        assertEquals("u1", built.getAuthor());
        assertNull(built.getCover());
        assertFalse(built.isFeatured());
    }

    // ---- CommentEndpoints ----

    private final org.comic_conmuseum.fan_forge.backend.persistence.CommentQueryBean comments =
            mock(org.comic_conmuseum.fan_forge.backend.persistence.CommentQueryBean.class);
    private final TransactionWrapper transactions = mock(TransactionWrapper.class);
    private final TransactionWrapper.Transaction tx = mock(TransactionWrapper.Transaction.class);

    @Test
    public void commentCreateRequiresParentAndText() throws Exception {
        CommentEndpoints ep = new CommentEndpoints(comments, transactions);
        CommentCreation c = new CommentCreation();
        c.setText("hi");
        assertEquals(HttpStatus.BAD_REQUEST, ep.createComment(c, user).getStatusCode());
        c.setText(null);
        c.setParent(1L);
        assertEquals(HttpStatus.BAD_REQUEST, ep.createComment(c, user).getStatusCode());
    }

    @Test
    public void commentCreateCommits() throws Exception {
        when(transactions.start()).thenReturn(tx);
        when(comments.create(any(Comment.class), org.mockito.ArgumentMatchers.eq(5L), any(User.class))).thenReturn(42L);
        CommentEndpoints ep = new CommentEndpoints(comments, transactions);
        CommentCreation c = new CommentCreation();
        c.setText("hi");
        c.setParent(5L);
        ResponseEntity<Long> r = ep.createComment(c, user);
        assertEquals(HttpStatus.OK, r.getStatusCode());
        assertEquals(Long.valueOf(42), r.getBody());
        verify(tx).commit();
        verify(tx).close();
    }

    @Test
    public void commentEditAndDelete() {
        when(transactions.start()).thenReturn(tx);
        CommentEndpoints ep = new CommentEndpoints(comments, transactions);
        CommentCreation c = new CommentCreation();
        c.setText("new");
        assertEquals(HttpStatus.NO_CONTENT, ep.editComment(7, c, user).getStatusCode());
        verify(tx).commit();
        assertEquals(HttpStatus.NO_CONTENT, ep.deleteComment(7, user).getStatusCode());
        verify(comments).delete(7, user);
    }

    @Test
    public void commentGetWrapsView() {
        Comment c = new Comment(3, "txt", "au", null, java.time.Instant.ofEpochSecond(5));
        when(comments.get(3)).thenReturn(c);
        ResponseEntity<CommentView> r = new CommentEndpoints(comments, transactions).getComment(3);
        assertEquals(3, r.getBody().id);
        assertEquals("txt", r.getBody().text);
    }

    // ---- SupportEndpoints ----

    private SurveyCreation validSurvey() {
        SurveyCreation s = new SurveyCreation();
        s.setVisits(3);
        s.setRating(5);
        java.util.Map<String, Boolean> pops = new java.util.HashMap<>();
        for (org.comic_conmuseum.fan_forge.backend.models.Survey.Population p
                : org.comic_conmuseum.fan_forge.backend.models.Survey.Population.values()) {
            pops.put(p.display(), true);
        }
        s.setPopulations(pops);
        return s;
    }

    @Test
    public void supportValidation() {
        SupportQueryBean q = mock(SupportQueryBean.class);
        SupportEndpoints ep = new SupportEndpoints(q);

        assertEquals(HttpStatus.BAD_REQUEST, ep.supportExhibit(1, new SurveyCreation(), user).getStatusCode());

        SurveyCreation missingPop = validSurvey();
        missingPop.setPopulations(Collections.<String, Boolean>emptyMap());
        assertEquals(HttpStatus.BAD_REQUEST, ep.supportExhibit(1, missingPop, user).getStatusCode());

        SurveyCreation badRating = validSurvey();
        badRating.setRating(11);
        assertEquals(HttpStatus.BAD_REQUEST, ep.supportExhibit(1, badRating, user).getStatusCode());
        badRating.setRating(-1);
        assertEquals(HttpStatus.BAD_REQUEST, ep.supportExhibit(1, badRating, user).getStatusCode());

        SurveyCreation badVisits = validSurvey();
        badVisits.setVisits(0);
        assertEquals(HttpStatus.BAD_REQUEST, ep.supportExhibit(1, badVisits, user).getStatusCode());
        badVisits.setVisits(11);
        assertEquals(HttpStatus.BAD_REQUEST, ep.supportExhibit(1, badVisits, user).getStatusCode());
    }

    @Test
    public void supportOutcomes() throws Exception {
        SupportQueryBean q = mock(SupportQueryBean.class);
        SupportEndpoints ep = new SupportEndpoints(q);
        when(q.createSupport(org.mockito.ArgumentMatchers.eq(1L), any(org.comic_conmuseum.fan_forge.backend.models.Survey.class)))
                .thenReturn(true);
        assertEquals(HttpStatus.NO_CONTENT, ep.supportExhibit(1, validSurvey(), user).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, ep.supportExhibit(2, validSurvey(), user).getStatusCode());

        when(q.deleteSupport(1, user)).thenReturn(true);
        assertEquals(HttpStatus.NO_CONTENT, ep.unsupportExhibit(1, user).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, ep.unsupportExhibit(2, user).getStatusCode());
    }
}
