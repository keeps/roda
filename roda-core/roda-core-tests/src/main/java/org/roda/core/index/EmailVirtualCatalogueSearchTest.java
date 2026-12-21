/**
 * The contents of this file are subject to the license and copyright
 * detailed in the LICENSE file at the root of the source
 * tree and available online at
 *
 * https://github.com/keeps/roda
 */
package org.roda.core.index;

import static org.testng.AssertJUnit.assertEquals;
import static org.testng.AssertJUnit.assertNotNull;
import static org.testng.AssertJUnit.assertTrue;

import java.net.URL;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.roda.core.CorporaConstants;
import org.roda.core.RodaCoreFactory;
import org.roda.core.data.common.RodaConstants;
import org.roda.core.data.exceptions.RODAException;
import org.roda.core.data.v2.index.FindRequest;
import org.roda.core.data.v2.index.IndexResult;
import org.roda.core.data.v2.index.facet.FacetFieldResult;
import org.roda.core.data.v2.index.facet.FacetValue;
import org.roda.core.data.v2.index.facet.Facets;
import org.roda.core.data.v2.index.facet.SimpleFacetParameter;
import org.roda.core.data.v2.index.filter.BasicSearchFilterParameter;
import org.roda.core.data.v2.index.filter.ChildOfFilterParameter;
import org.roda.core.data.v2.index.filter.Filter;
import org.roda.core.data.v2.index.filter.SimpleFilterParameter;
import org.roda.core.data.v2.index.sort.SortParameter;
import org.roda.core.data.v2.index.sort.Sorter;
import org.roda.core.data.v2.index.sublist.Sublist;
import org.roda.core.data.v2.ip.IndexedAIP;
import org.roda.core.data.v2.user.User;
import org.roda.core.index.utils.IterableIndexResult;
import org.roda.core.model.ModelService;
import org.roda.core.security.LdapUtilityTestHelper;
import org.roda.core.storage.DefaultStoragePath;
import org.roda.core.storage.StorageService;
import org.roda.core.storage.fs.FileStorageService;
import org.roda.core.util.IdUtils;
import org.testng.annotations.AfterClass;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

/**
 * Backend contract for the "virtual catalogue" search (Nested Documents UI, phase 2, #3662).
 *
 * Every request here is built exactly the way the web UI builds it for a virtual catalogue
 * list: a {@link ChildOfFilterParameter} whose block mask comes from
 * {@code ui.lists.<listId>.catalogue.childOf.filter}, optionally followed (at the top level of
 * the filter, as SearchPanel does for incremental filters) by the basic search box parameter,
 * with the list's configured columns as fieldsToReturn.
 *
 * Fixture (indexed in this order on purpose, so that a plain AIP sits between two email
 * archives in the index):
 * <ul>
 * <li>email archive A: 3 emails, READ for "emailgroup"</li>
 * <li>plain AIP (DC, no nested documents): READ for "emailgroup"</li>
 * <li>email archive B: 2 emails, READ for "othergroup"</li>
 * </ul>
 */
@Test(groups = {RodaConstants.TEST_GROUP_ALL, RodaConstants.TEST_GROUP_DEV, RodaConstants.TEST_GROUP_TRAVIS})
public class EmailVirtualCatalogueSearchTest {

  private static final String CONTENT_TYPE = "content_type";
  private static final String EMAIL_ARCHIVE_CONTENT_TYPE = "emailarchive";
  private static final String SUBJECT = "subject_txt";
  private static final String SENDER = "sender_s";
  private static final String SENT_DATE = "sentDate_dt";

  private static final List<String> FIELDS_TO_RETURN = List.of(RodaConstants.INDEX_UUID, RodaConstants.INDEX_ID,
    SUBJECT, SENDER, SENT_DATE);

  private static ModelService model;
  private static IndexService index;
  private static LdapUtilityTestHelper ldapUtilityTestHelper;
  private static StorageService corporaService;

  private String archiveA;
  private String plainAip;
  private String archiveB;

  @BeforeClass
  public static void setUp() throws Exception {
    ldapUtilityTestHelper = new LdapUtilityTestHelper();

    RodaCoreFactory.instantiateTest(true, true, false, false, false, false, false,
      ldapUtilityTestHelper.getLdapUtility());

    model = RodaCoreFactory.getModelService();
    index = RodaCoreFactory.getIndexService();

    URL corporaURL = EmailVirtualCatalogueSearchTest.class.getResource("/corpora");
    corporaService = new FileStorageService(Paths.get(corporaURL.toURI()));
  }

  @AfterClass
  public static void tearDown() throws Exception {
    IndexTestUtils.resetIndex();
    ldapUtilityTestHelper.shutdown();
    RodaCoreFactory.shutdown();
  }

  @BeforeMethod
  public void createFixture() throws RODAException {
    IndexTestUtils.resetIndex();
    archiveA = createAIP(CorporaConstants.SOURCE_AIP_EMAIL_ARCHIVE_A);
    plainAip = createAIP(CorporaConstants.SOURCE_AIP_EMAIL_PLAIN);
    archiveB = createAIP(CorporaConstants.SOURCE_AIP_EMAIL_ARCHIVE_B);
  }

  @AfterMethod
  public void deleteFixture() throws RODAException {
    model.deleteAIP(archiveA);
    model.deleteAIP(plainAip);
    model.deleteAIP(archiveB);
  }

  private String createAIP(String corporaAipId) throws RODAException {
    String aipId = IdUtils.createUUID();
    model.createAIP(aipId, corporaService,
      DefaultStoragePath.parse(CorporaConstants.SOURCE_AIP_CONTAINER, corporaAipId), RodaConstants.ADMIN);
    index.commitAIPs();
    return aipId;
  }

  private static Filter virtualCatalogueFilter() {
    return new Filter(
      new ChildOfFilterParameter(null, new SimpleFilterParameter(CONTENT_TYPE, EMAIL_ARCHIVE_CONTENT_TYPE)));
  }

  private static Filter virtualCatalogueFilterWithBasicSearch(String query) {
    Filter filter = virtualCatalogueFilter();
    filter.add(new BasicSearchFilterParameter(RodaConstants.INDEX_SEARCH, query));
    return filter;
  }

  private static IndexResult<IndexedAIP> find(Filter filter, User user) throws RODAException {
    return find(filter, user, false);
  }

  private static IndexResult<IndexedAIP> find(Filter filter, User user, boolean onlyActive) throws RODAException {
    return index.find(IndexedAIP.class,
      FindRequest.getBuilder(filter, onlyActive).withSublist(new Sublist(0, 50))
        .withFieldsToReturn(FIELDS_TO_RETURN).build(),
      user);
  }

  private static User user(String name, String group) {
    User user = new User(name, name, "", false);
    user.addGroup(group);
    return user;
  }

  private static User admin() {
    return new User(RodaConstants.ADMIN, RodaConstants.ADMIN, "", false);
  }

  private static Set<String> subjects(IndexResult<IndexedAIP> result) {
    Set<String> subjects = new HashSet<>();
    for (IndexedAIP child : result.getResults()) {
      Object value = child.getFields().get(SUBJECT);
      if (value instanceof List<?> list) {
        list.forEach(v -> subjects.add(String.valueOf(v)));
      } else if (value != null) {
        subjects.add(String.valueOf(value));
      }
    }
    return subjects;
  }

  @Test
  public void testUserSeesOnlyEmailsOfReadableArchives() throws RODAException {
    IndexResult<IndexedAIP> result = find(virtualCatalogueFilter(), user("emailuser", "emailgroup"));

    assertEquals("Only the 3 emails of archive A should be returned (no parent, no plain AIP, no archive B)", 3,
      result.getTotalCount());
    assertEquals(Set.of("Re: Quarterly Report", "Holiday schedule", "Budget draft"), subjects(result));
  }

  @Test
  public void testUserWithoutPermissionsSeesNothing() throws RODAException {
    IndexResult<IndexedAIP> result = find(virtualCatalogueFilter(), user("nobody", "unrelatedgroup"));
    assertEquals(0, result.getTotalCount());
  }

  @Test
  public void testAdminSeesEmailsOfAllArchives() throws RODAException {
    IndexResult<IndexedAIP> result = find(virtualCatalogueFilter(), admin());

    assertEquals("Admin should get the emails of both archives and nothing else", 5, result.getTotalCount());
  }

  @Test
  public void testBasicSearchBoxIsAppliedToEmails() throws RODAException {
    IndexResult<IndexedAIP> userResult = find(virtualCatalogueFilterWithBasicSearch("Quarterly"),
      user("emailuser", "emailgroup"));
    assertEquals("Search box term must filter the emails, not be ignored", Set.of("Re: Quarterly Report"),
      subjects(userResult));
    assertEquals(1, userResult.getTotalCount());

    IndexResult<IndexedAIP> adminResult = find(virtualCatalogueFilterWithBasicSearch("Quarterly"), admin());
    assertEquals(Set.of("Re: Quarterly Report", "Quarterly Report final version"), subjects(adminResult));

    IndexResult<IndexedAIP> noMatch = find(virtualCatalogueFilterWithBasicSearch("nonexistentterm"), admin());
    assertEquals(0, noMatch.getTotalCount());
  }

  @Test
  public void testChildUUIDIdentifiesParentAIPAndFieldsAreReturned() throws RODAException {
    IndexResult<IndexedAIP> result = find(virtualCatalogueFilter(), user("emailuser", "emailgroup"));
    assertEquals(3, result.getTotalCount());

    for (IndexedAIP child : result.getResults()) {
      String uuid = child.getUUID();
      assertNotNull(uuid);
      assertTrue("Child UUID should be <parentUUID>/<field>#<n> but was " + uuid, uuid.startsWith(archiveA + "/"));
      assertEquals(archiveA, uuid.split("/")[0]);

      assertNotNull("subject should be in fields", child.getFields().get(SUBJECT));
      assertNotNull("sender should be in fields", child.getFields().get(SENDER));
      assertNotNull("sent date should be in fields", child.getFields().get(SENT_DATE));
    }
  }

  @Test
  public void testSortBySentDateAndFacetBySender() throws RODAException {
    FindRequest request = FindRequest.getBuilder(virtualCatalogueFilter(), false).withSublist(new Sublist(0, 50))
      .withFieldsToReturn(FIELDS_TO_RETURN).withSorter(new Sorter(new SortParameter(SENT_DATE, true)))
      .withFacets(new Facets(new SimpleFacetParameter(SENDER))).build();
    IndexResult<IndexedAIP> result = index.find(IndexedAIP.class, request, user("emailuser", "emailgroup"));

    List<String> subjectsInOrder = new ArrayList<>();
    for (IndexedAIP child : result.getResults()) {
      Object value = child.getFields().get(SUBJECT);
      subjectsInOrder.add(value instanceof List<?> list ? String.valueOf(list.get(0)) : String.valueOf(value));
    }
    assertEquals(List.of("Budget draft", "Holiday schedule", "Re: Quarterly Report"), subjectsInOrder);

    FacetFieldResult senderFacet = result.getFacetResults().stream().filter(f -> SENDER.equals(f.getField()))
      .findFirst().orElse(null);
    assertNotNull("sender facet should be present", senderFacet);
    long mariaCount = senderFacet.getValues().stream().filter(v -> "maria.costa@example.org".equals(v.getValue()))
      .mapToLong(FacetValue::getCount).sum();
    assertEquals(2, mariaCount);
  }

  @Test
  public void testNormalAIPSearchDoesNotReturnEmails() throws RODAException {
    IndexResult<IndexedAIP> result = index.find(IndexedAIP.class, FindRequest.getBuilder(Filter.ALL, false).build(),
      admin());
    assertEquals("Only the 3 parent AIPs, never their nested emails", 3, result.getTotalCount());
  }

  @Test
  public void testOnlyActiveExcludesEmailsOfInactiveArchives() throws RODAException {
    String inactiveArchive = createAIP(CorporaConstants.SOURCE_AIP_EMAIL_ARCHIVE_INACTIVE);
    try {
      User user = user("emailuser", "emailgroup");
      assertEquals("Emails of an AIP that is not active must be hidden when only active AIPs are requested", 3,
        find(virtualCatalogueFilter(), user, true).getTotalCount());
      assertEquals(4, find(virtualCatalogueFilter(), user, false).getTotalCount());

      assertEquals(5, find(virtualCatalogueFilter(), admin(), true).getTotalCount());
      assertEquals(6, find(virtualCatalogueFilter(), admin(), false).getTotalCount());
    } finally {
      model.deleteAIP(inactiveArchive);
    }
  }

  @Test
  public void testRequestFilterIsNotModified() throws RODAException {
    Filter filter = virtualCatalogueFilterWithBasicSearch("Quarterly");
    Filter original = new Filter(virtualCatalogueFilterWithBasicSearch("Quarterly"));

    User user = user("emailuser", "emailgroup");
    assertEquals(1, find(filter, user, true).getTotalCount());
    assertEquals("Permissions must not be added to the caller's filter", original, filter);
    assertEquals("Reusing the same filter must give the same result", 1, find(filter, user, true).getTotalCount());
  }

  @Test
  public void testFindAllWithCursorAppliesNestedPermissions() throws Exception {
    long count = 0;
    try (IterableIndexResult<IndexedAIP> result = index.findAll(IndexedAIP.class, virtualCatalogueFilter(),
      user("emailuser", "emailgroup"), true, FIELDS_TO_RETURN)) {
      for (IndexedAIP child : result) {
        assertTrue(child.getUUID().startsWith(archiveA + "/"));
        count++;
      }
    }
    assertEquals(3, count);
  }

  @Test
  public void testCountDoesNotIncludeEmails() throws RODAException {
    assertEquals(Long.valueOf(3), index.count(IndexedAIP.class, Filter.ALL));
    assertEquals(Long.valueOf(3), index.count(IndexedAIP.class, Filter.ALL, admin(), false));
    assertEquals(Long.valueOf(3), index.count(IndexedAIP.class, virtualCatalogueFilter(),
      user("emailuser", "emailgroup"), true));
  }
}
