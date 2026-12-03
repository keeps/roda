/**
 * The contents of this file are subject to the license and copyright
 * detailed in the LICENSE file at the root of the source
 * tree and available online at
 *
 * https://github.com/keeps/roda
 */
package org.roda.core.index;

import java.net.URL;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import org.roda.core.CorporaConstants;
import org.roda.core.RodaCoreFactory;
import org.roda.core.TestsHelper;
import org.roda.core.data.common.RodaConstants;
import org.roda.core.data.v2.index.FindRequest;
import org.roda.core.data.v2.index.IndexResult;
import org.roda.core.data.v2.index.IsIndexed;
import org.roda.core.data.v2.index.filter.BasicSearchFilterParameter;
import org.roda.core.data.v2.index.filter.EDismaxSimpleQueryFilterParameter;
import org.roda.core.data.v2.index.filter.Filter;
import org.roda.core.data.v2.index.filter.FilterParameter;
import org.roda.core.data.v2.index.filter.SimpleFilterParameter;
import org.roda.core.data.v2.index.sublist.Sublist;
import org.roda.core.data.v2.ip.IndexedAIP;
import org.roda.core.data.v2.log.AuditLogRequestHeaders;
import org.roda.core.data.v2.log.LogEntry;
import org.roda.core.data.v2.log.LogEntryState;
import org.roda.core.model.ModelService;
import org.roda.core.security.LdapUtilityTestHelper;
import org.roda.core.storage.DefaultStoragePath;
import org.roda.core.storage.StorageService;
import org.roda.core.storage.fs.FSUtils;
import org.roda.core.storage.fs.FileStorageService;
import org.roda.core.util.IdUtils;
import org.testng.Assert;
import org.testng.annotations.AfterClass;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

/**
 * Basic search with EDISMAX (and highlighting) must return exactly the same
 * results as the legacy basic search, for any text a user may type in the
 * search box. Highlighting information may be added, but it must never change
 * which results are returned.
 *
 * @author Alexandre Flores <aflores@keep.pt>
 */
@Test(groups = {RodaConstants.TEST_GROUP_ALL, RodaConstants.TEST_GROUP_DEV, RodaConstants.TEST_GROUP_TRAVIS})
public class EDismaxBasicSearchTest {

  /** AIPs from the test corpora, which carry descriptive metadata. */
  private static final List<String> CORPORA_AIPS = Arrays.asList(CorporaConstants.SOURCE_AIP_ID, "AIP_2",
    CorporaConstants.SOURCE_AIP_ID_3, "AIP_4", "AIP_VERSION_EAD_3");

  /** The query fields RODA's default configuration uses for AIPs. */
  private static final List<String> AIP_QUERY_FIELDS = Arrays.asList(RodaConstants.INDEX_ID,
    RodaConstants.INDEX_UUID, RodaConstants.INDEX_SEARCH, "unitId_txt", RodaConstants.AIP_TITLE,
    RodaConstants.AIP_DESCRIPTION, "origination_txt", RodaConstants.INGEST_SIP_IDS, RodaConstants.AIP_DATE_INITIAL,
    RodaConstants.AIP_DATE_FINAL, RodaConstants.AIP_LEVEL, RodaConstants.AIP_TYPE);

  /** The same query fields, with per-field weights. */
  private static final List<String> AIP_WEIGHTED_QUERY_FIELDS = Arrays.asList(RodaConstants.INDEX_ID + "^3",
    RodaConstants.INDEX_UUID, RodaConstants.INDEX_SEARCH + "^0.5", "unitId_txt^2", RodaConstants.AIP_TITLE + "^4",
    RodaConstants.AIP_DESCRIPTION + "^2", "origination_txt", RodaConstants.INGEST_SIP_IDS,
    RodaConstants.AIP_DATE_INITIAL, RodaConstants.AIP_DATE_FINAL, RodaConstants.AIP_LEVEL, RodaConstants.AIP_TYPE);

  /** The query fields RODA's default configuration uses for audit logs. */
  private static final List<String> LOG_QUERY_FIELDS = Arrays.asList(RodaConstants.INDEX_ID, RodaConstants.INDEX_UUID,
    RodaConstants.INDEX_SEARCH, RodaConstants.LOG_DATETIME, RodaConstants.LOG_ADDRESS,
    RodaConstants.LOG_ACTION_COMPONENT, RodaConstants.LOG_ACTION_METHOD, RodaConstants.LOG_USERNAME,
    RodaConstants.LOG_STATE);

  private static final List<String> AIP_HIGHLIGHT_FIELDS = Arrays.asList(RodaConstants.AIP_TITLE,
    RodaConstants.AIP_DESCRIPTION, RodaConstants.AIP_LEVEL);

  private static final List<String> LOG_HIGHLIGHT_FIELDS = Arrays.asList(RodaConstants.LOG_ACTION_COMPONENT,
    RodaConstants.LOG_ACTION_METHOD, RodaConstants.LOG_USERNAME);

  private static Path basePath;
  private static ModelService model;
  private static IndexService index;
  private static LdapUtilityTestHelper ldapUtilityTestHelper;

  /** Marks this test's audit log entries, so other entries never interfere. */
  private static String logComponent;

  @BeforeClass
  public static void setUp() throws Exception {
    basePath = TestsHelper.createBaseTempDir(EDismaxBasicSearchTest.class, true);
    ldapUtilityTestHelper = new LdapUtilityTestHelper();

    boolean deploySolr = true;
    boolean deployLdap = true;
    boolean deployFolderMonitor = false;
    boolean deployOrchestrator = false;
    boolean deployPluginManager = false;
    boolean deployDefaultResources = false;
    RodaCoreFactory.instantiateTest(deploySolr, deployLdap, deployFolderMonitor, deployOrchestrator,
      deployPluginManager, deployDefaultResources, false, ldapUtilityTestHelper.getLdapUtility());

    model = RodaCoreFactory.getModelService();
    index = RodaCoreFactory.getIndexService();

    URL corporaURL = EDismaxBasicSearchTest.class.getResource("/corpora");
    StorageService corporaService = new FileStorageService(Paths.get(corporaURL.toURI()));
    for (String corporaAip : CORPORA_AIPS) {
      model.createAIP(IdUtils.createUUID(), corporaService,
        DefaultStoragePath.parse(CorporaConstants.SOURCE_AIP_CONTAINER, corporaAip), RodaConstants.ADMIN);
    }
    index.commitAIPs();

    logComponent = "org.roda.wui.api.v2.controller.EDismaxTest" + IdUtils.createUUID().replace("-", "");
    String[][] logs = {{"find", RodaConstants.ADMIN, "127.0.0.1"}, {"retrieve", RodaConstants.ADMIN, "10.0.0.2"},
      {"deleteAIP", "researcher", "127.0.0.1"}, {"Find", "Archivist", "192.168.1.10"},
      {"createJob", "admin2", "::1"}};
    for (String[] log : logs) {
      model.addLogEntry(logEntry(log[0], log[1], log[2]), RodaCoreFactory.getLogPath());
    }
    index.commit(LogEntry.class);
  }

  @AfterClass(alwaysRun = true)
  public static void tearDown() throws Exception {
    try {
      IndexTestUtils.resetIndex();
      if (ldapUtilityTestHelper != null) {
        ldapUtilityTestHelper.shutdown();
      }
      RodaCoreFactory.shutdown();
    } finally {
      if (basePath != null) {
        FSUtils.deletePath(basePath);
      }
    }
  }

  /**
   * Text a user may type in the basic search box: words found in the indexed
   * content, words that are not, mixed case, phrases, identifiers, and text
   * that is query syntax for EDISMAX but plain text for the legacy search.
   */
  @DataProvider(name = "searchTexts")
  public static Object[][] searchTexts() {
    String[] texts = {"example", "Example", "My example", "my EXAMPLE", "keeps", "KEEPS", "National Park",
      "\"very nice example\"", "\"nice very\"", "nonexistentword", "example nonexistentword", "exam", "exam*",
      "ex?mple", "395", "PT-KEEPS", "AIP_1", "fonds", "series", "item", "example AND keeps", "example OR keeps",
      "example and keeps", "AND", "OR", "NOT", "NOT example", "-example", "+example", "!example", "example~",
      "example^2", "title:example", "level:fonds", "foo:bar", "(example", "example)", "\"unbalanced", "[example",
      "{example}", "C++", "a/b", "back\\slash", "it's", "50%", "e-mail", "2024-01-01", "*", "?", "&&", "||", "find",
      "Find", "deleteAIP", "researcher", "admin", "127.0.0.1", "::1", "success", "SUCCESS", "createJob admin2"};
    Object[][] data = new Object[texts.length][];
    for (int i = 0; i < texts.length; i++) {
      data[i] = new Object[] {texts[i]};
    }
    return data;
  }

  @Test(dataProvider = "searchTexts")
  public void aipResultsAreTheSameWithEDismax(String text) throws Exception {
    Filter scope = Filter.ALL;
    Set<String> legacy = legacySearch(IndexedAIP.class, scope, text);

    assertSameResults(IndexedAIP.class, scope, text, legacy, Collections.emptyList(), AIP_HIGHLIGHT_FIELDS);
    assertSameResults(IndexedAIP.class, scope, text, legacy, AIP_QUERY_FIELDS, AIP_HIGHLIGHT_FIELDS);
    assertSameResults(IndexedAIP.class, scope, text, legacy, AIP_WEIGHTED_QUERY_FIELDS, AIP_HIGHLIGHT_FIELDS);
  }

  @Test(dataProvider = "searchTexts")
  public void auditLogResultsAreTheSameWithEDismax(String text) throws Exception {
    Filter scope = new Filter(new SimpleFilterParameter(RodaConstants.LOG_ACTION_COMPONENT, logComponent));
    Set<String> legacy = legacySearch(LogEntry.class, scope, text);

    assertSameResults(LogEntry.class, scope, text, legacy, Collections.emptyList(), LOG_HIGHLIGHT_FIELDS);
    assertSameResults(LogEntry.class, scope, text, legacy, LOG_QUERY_FIELDS, LOG_HIGHLIGHT_FIELDS);
  }

  @Test
  public void edismaxHighlightsAMatchingWord() throws Exception {
    FindRequest request = request(new Filter(new EDismaxSimpleQueryFilterParameter(AIP_QUERY_FIELDS, "example")),
      true, AIP_HIGHLIGHT_FIELDS);
    IndexResult<IndexedAIP> result = index.find(IndexedAIP.class, request, null);

    Assert.assertTrue(result.getTotalCount() > 0, "the corpora AIPs mention 'example'");
    Assert.assertNotNull(result.getHighlightingInfo(), "highlighting was requested");
    boolean highlighted = result.getHighlightingInfo().values().stream()
      .flatMap(fields -> fields.values().stream()).flatMap(List::stream).anyMatch(snippet -> snippet.contains("<b>"));
    Assert.assertTrue(highlighted, "some result has a highlighted excerpt: " + result.getHighlightingInfo());
  }

  /**
   * Checks EDISMAX, with and without highlighting, and the legacy search with
   * highlighting, against the legacy search results.
   */
  private static <T extends IsIndexed> void assertSameResults(Class<T> classToSearch, Filter scope, String text,
    Set<String> legacy, List<String> queryFields, List<String> highlightFields) throws Exception {
    FilterParameter edismax = new EDismaxSimpleQueryFilterParameter(queryFields, text);

    assertSame(search(classToSearch, scope, edismax, false, highlightFields), legacy,
      "EDISMAX (qf=" + queryFields + ") returns the legacy results for '" + text + "'");
    assertSame(search(classToSearch, scope, edismax, true, highlightFields), legacy,
      "EDISMAX (qf=" + queryFields + ") with highlighting returns the legacy results for '" + text + "'");
    assertSame(search(classToSearch, scope, new BasicSearchFilterParameter(RodaConstants.INDEX_SEARCH, text), true,
      highlightFields), legacy, "the legacy search with highlighting returns the legacy results for '" + text + "'");
  }

  private static void assertSame(Set<String> actual, Set<String> legacy, String message) {
    Assert.assertEquals(actual, legacy, message + ": legacy found " + legacy + " but this found " + actual);
  }

  private static <T extends IsIndexed> Set<String> legacySearch(Class<T> classToSearch, Filter scope, String text)
    throws Exception {
    return search(classToSearch, scope, new BasicSearchFilterParameter(RodaConstants.INDEX_SEARCH, text), false,
      Collections.emptyList());
  }

  /**
   * Runs a basic search the way the search panel builds it (the search
   * parameter added to the list's own filter) and returns the found UUIDs, or
   * the error it failed with, so failures are compared too.
   */
  private static <T extends IsIndexed> Set<String> search(Class<T> classToSearch, Filter scope,
    FilterParameter searchParameter, boolean highlighting, List<String> highlightFields) {
    Filter filter = new Filter(scope);
    filter.add(searchParameter);
    Set<String> found = new TreeSet<>();
    try {
      IndexResult<T> result = index.find(classToSearch, request(filter, highlighting, highlightFields), null);
      for (T item : result.getResults()) {
        found.add(item.getUUID());
      }
      Assert.assertEquals(result.getTotalCount(), found.size(), "all results fit in one page");
    } catch (Exception e) {
      found.add("ERROR " + e.getClass().getSimpleName());
    }
    return found;
  }

  private static FindRequest request(Filter filter, boolean highlighting, List<String> highlightFields) {
    return FindRequest.getBuilder(filter, false).withSublist(new Sublist(0, 1000)).withHighlighting(highlighting)
      .withHighlightedFields(highlighting ? highlightFields : Collections.emptyList()).build();
  }

  private static LogEntry logEntry(String method, String username, String address) {
    LogEntry entry = new LogEntry();
    entry.setUUID(IdUtils.createUUID());
    entry.setAddress(address);
    entry.setUsername(username);
    entry.setActionComponent(logComponent);
    entry.setActionMethod(method);
    entry.setParameters(new ArrayList<>());
    entry.setDuration(1);
    entry.setDatetime(new Date());
    entry.setState(LogEntryState.SUCCESS);
    entry.setAuditLogRequestHeaders(new AuditLogRequestHeaders(IdUtils.createUUID(), "reason", "type"));
    return entry;
  }
}
