/**
 * The contents of this file are subject to the license and copyright
 * detailed in the LICENSE file at the root of the source
 * tree and available online at
 *
 * https://github.com/keeps/roda
 */
package org.roda.core.plugins.orchestrate;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.roda.core.RodaCoreFactory;
import org.roda.core.common.pekko.Messages;
import org.roda.core.common.pekko.messages.jobs.JobPartialUpdate;
import org.roda.core.data.common.RodaConstants;
import org.roda.core.data.common.RodaConstants.NodeType;
import org.roda.core.data.exceptions.AlreadyExistsException;
import org.roda.core.data.exceptions.AuthorizationDeniedException;
import org.roda.core.data.exceptions.GenericException;
import org.roda.core.data.exceptions.InvalidParameterException;
import org.roda.core.data.exceptions.NotFoundException;
import org.roda.core.data.exceptions.RODAException;
import org.roda.core.data.exceptions.RequestNotValidException;
import org.roda.core.data.v2.IsRODAObject;
import org.roda.core.data.v2.LiteOptionalWithCause;
import org.roda.core.data.v2.LiteRODAObject;
import org.roda.core.data.v2.index.IsIndexed;
import org.roda.core.data.v2.index.filter.Filter;
import org.roda.core.data.v2.index.filter.NotSimpleFilterParameter;
import org.roda.core.data.v2.index.filter.OneOfManyFilterParameter;
import org.roda.core.data.v2.index.filter.SimpleFilterParameter;
import org.roda.core.data.v2.index.select.SelectedItems;
import org.roda.core.data.v2.index.select.SelectedItemsList;
import org.roda.core.data.v2.ip.AIP;
import org.roda.core.data.v2.ip.AIPState;
import org.roda.core.data.v2.ip.DIP;
import org.roda.core.data.v2.ip.File;
import org.roda.core.data.v2.ip.IndexedAIP;
import org.roda.core.data.v2.ip.IndexedFile;
import org.roda.core.data.v2.ip.IndexedRepresentation;
import org.roda.core.data.v2.ip.Permissions;
import org.roda.core.data.v2.ip.Permissions.PermissionType;
import org.roda.core.data.v2.ip.Representation;
import org.roda.core.data.v2.ip.metadata.IndexedPreservationAgent;
import org.roda.core.data.v2.ip.metadata.IndexedPreservationEvent;
import org.roda.core.data.v2.ip.metadata.PreservationMetadata;
import org.roda.core.data.v2.jobs.IndexedJob;
import org.roda.core.data.v2.jobs.Job;
import org.roda.core.data.v2.jobs.Job.JOB_STATE;
import org.roda.core.data.v2.jobs.JobPriority;
import org.roda.core.data.v2.jobs.JobStats;
import org.roda.core.data.v2.ri.RepresentationInformation;
import org.roda.core.data.v2.risks.Risk;
import org.roda.core.data.v2.risks.RiskIncidence;
import org.roda.core.data.v2.user.User;
import org.roda.core.index.IndexService;
import org.roda.core.index.utils.IterableIndexResult;
import org.roda.core.model.LiteRODAObjectFactory;
import org.roda.core.model.ModelService;
import org.roda.core.model.utils.UserUtility;
import org.roda.core.plugins.Plugin;
import org.roda.core.plugins.PluginException;
import org.roda.core.plugins.PluginHelper;
import org.roda.core.plugins.base.maintenance.reindex.ReindexRodaEntityPlugin;
import org.roda.core.security.ObjectAccess;
import org.roda.core.storage.fs.FSUtils;
import org.roda.core.storage.utils.RODAInstanceUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class JobsHelper {
  private static final Logger LOGGER = LoggerFactory.getLogger(JobsHelper.class);

  private static final String NUMBER_OF_JOB_WORKERS_PROPERTY = "core.orchestrator.nr_of_jobs_workers";
  private static final String BLOCK_SIZE_PROPERTY = "core.orchestrator.block_size";
  private static final int DEFAULT_BLOCK_SIZE = 100;
  private static final String SYNC_TIMEOUT_PROPERTY = "core.orchestrator.sync_timeout";
  private static final int DEFAULT_SYNC_TIMEOUT = 600;
  private static final String MAX_JOBS_IN_PARALLEL_PROPERTY = "core.orchestrator.max_jobs_in_parallel";
  private static final String MAX_LIMITED_JOBS_IN_PARALLEL_PROPERTY = "core.orchestrator.max_limited_jobs_in_parallel";
  private static final String NUMBER_OF_LIMITED_JOB_WORKERS_PROPERTY = "core.orchestrator.nr_of_limited_jobs_workers";
  private static final int DEFAULT_NUMBER_OF_LIMITED_JOBS_WORKERS = 1;

  private static final String LINE_SEPARATOR = System.lineSeparator();

  public static final String CREATE_JOB = RodaConstants.PERMISSION_METHOD_CREATE_JOB;
  private static final String RESTRICTED_PLUGINS_PROPERTY = "core.plugins.restricted[]";

  private JobsHelper() {
    // do nothing
  }

  /**
   * Whether the user may only start the preservation actions given to them
   * (roles {@code job.create.<alias>}), and only on the records where they hold
   * the permission each action needs. Administrators and users who can create
   * any job are not restricted.
   */
  public static boolean isRestricted(User user) {
    if (UserUtility.isAdministrator(user) || hasRoleOf(user, CREATE_JOB)) {
      return false;
    }
    return !aliasesOf(user).isEmpty();
  }

  /**
   * The aliases of the preservation actions the user was given, directly or
   * through a group.
   */
  public static List<String> aliasesOf(User user) {
    return aliases().stream().filter(alias -> hasRoleOf(user, createJobMethod(alias))).collect(Collectors.toList());
  }

  /**
   * The plugin classes of the preservation actions the user was given.
   */
  public static Set<String> pluginsOf(User user) {
    return aliasesOf(user).stream().map(JobsHelper::pluginOf).filter(Objects::nonNull).collect(Collectors.toSet());
  }

  /**
   * The aliases of the preservation actions that can be given to restricted
   * users.
   */
  public static List<String> aliases() {
    return RodaCoreFactory.getRodaConfigurationAsList(RESTRICTED_PLUGINS_PROPERTY);
  }

  /**
   * The alias whose plugin is the given class, or {@code null} if that plugin
   * can't be given to restricted users.
   */
  public static String aliasOf(String pluginClass) {
    if (pluginClass == null) {
      return null;
    }
    return aliases().stream()
      .filter(alias -> pluginClass.equals(pluginOf(alias)))
      .findFirst().orElse(null);
  }

  /**
   * The plugin class of the action with this alias, or {@code null} if it isn't
   * configured.
   */
  public static String pluginOf(String alias) {
    return RodaCoreFactory.getRodaConfigurationAsString(RESTRICTED_PLUGINS_PROPERTY + "." + alias + ".plugin");
  }

  /**
   * The role that allows a user to run the action with this alias, or
   * {@code null} if it isn't configured.
   */
  public static String roleOf(String alias) {
    List<String> roles = RodaCoreFactory.getRodaConfigurationAsList("core.roles." + createJobMethod(alias));
    return roles.isEmpty() ? null : roles.get(0);
  }

  /**
   * The permission a restricted user must hold on each record to run the action
   * with this alias, or {@code null} if it isn't configured.
   */
  public static PermissionType requiredPermission(String alias) {
    String value = RodaCoreFactory.getRodaConfigurationAsString("core.permissions." + createJobMethod(alias));
    return value == null ? null : PermissionType.valueOf(value.trim());
  }

  /**
   * The permissions of a job created by a restricted user: the user can read and
   * update it, and the user's groups can read it.
   */
  public static Permissions creatorPermissions(User user) {
    Permissions permissions = new Permissions();
    permissions.setUserPermissions(user.getName(), EnumSet.of(PermissionType.READ, PermissionType.UPDATE));
    for (String group : user.getGroups()) {
      permissions.setGroupPermissions(group, EnumSet.of(PermissionType.READ));
    }
    return permissions;
  }

  /**
   * The user a restricted job runs for, as they are now, or {@code null} if the
   * job isn't restricted.
   */
  public static User restrictedCreator(ModelService model, Job job)
    throws GenericException, AuthorizationDeniedException {
    if (!Boolean.TRUE.equals(job.getRestricted())) {
      return null;
    }
    User creator = model.retrieveUser(job.getUsername());
    if (creator == null || creator.getName() == null) {
      throw new AuthorizationDeniedException("The user who created the restricted job was not found");
    }
    return creator;
  }

  /**
   * Replaces the records the creator of a restricted job can't use with
   * failures, which the plugin reports like any record it could not load.
   */
  public static List<LiteOptionalWithCause> refuseNotAllowed(ModelService model, Job job, User creator,
    List<LiteOptionalWithCause> block) {
    if (creator == null) {
      return block;
    }
    PermissionType needed = requiredPermission(aliasOf(job.getPlugin()));
    Map<String, Boolean> allowedByAIP = new HashMap<>();
    List<LiteOptionalWithCause> checked = new ArrayList<>(block.size());
    for (LiteOptionalWithCause item : block) {
      Optional<LiteRODAObject> lite = item.getLite();
      if (lite.isEmpty()) {
        checked.add(item);
        continue;
      }
      String aipId = aipIdOf(lite.get());
      if (needed != null && aipId != null
        && allowedByAIP.computeIfAbsent(aipId, id -> allowsOnAIP(model, creator, id, needed))) {
        checked.add(item);
      } else {
        String message = aipId == null ? "This action can't run on " + lite.get().getInfo()
          : "The user '" + creator.getName() + "' doesn't have " + needed + " permission on AIP '" + aipId + "'";
        checked.add(LiteOptionalWithCause.refused(lite.get(), AuthorizationDeniedException.class.getName(), message));
      }
    }
    return checked;
  }

  private static String aipIdOf(LiteRODAObject lite) {
    String[] parts = lite.getInfo().split(LiteRODAObjectFactory.SEPARATOR_REGEX);
    boolean underAIP = parts[0].equals(AIP.class.getName()) || parts[0].equals(Representation.class.getName())
      || parts[0].equals(File.class.getName());
    if (!underAIP || parts.length < 2) {
      return null;
    }
    try {
      return LiteRODAObjectFactory.decodeId(parts[1]);
    } catch (GenericException e) {
      return null;
    }
  }

  private static boolean allowsOnAIP(ModelService model, User user, String aipId, PermissionType needed) {
    try {
      return ObjectAccess.allows(user, model.retrieveAIP(aipId), needed);
    } catch (RODAException e) {
      LOGGER.warn("Could not check the permissions of AIP '{}': {}", aipId, e.getMessage());
      return false;
    }
  }

  private static String createJobMethod(String alias) {
    return CREATE_JOB + "(" + alias + ")";
  }

  private static boolean hasRoleOf(User user, String method) {
    return RodaCoreFactory.getRodaConfigurationAsList("core.roles." + method).stream()
      .anyMatch(user.getAllRoles()::contains);
  }

  /**
   * The jobs that have not reached a final state. Read from the index, so it
   * also sees the jobs of other instances that share it.
   */
  public static List<IndexedJob> findActiveJobs(IndexService index)
    throws GenericException, RequestNotValidException, IOException {
    Filter activeJobs = new Filter();
    for (JOB_STATE state : JOB_STATE.values()) {
      if (Job.isFinalState(state)) {
        activeJobs.add(new NotSimpleFilterParameter(RodaConstants.JOB_STATE, state.toString()));
      }
    }

    List<IndexedJob> jobs = new ArrayList<>();
    try (IterableIndexResult<IndexedJob> result = index.findAll(IndexedJob.class, activeJobs,
      Arrays.asList(RodaConstants.INDEX_UUID, RodaConstants.JOB_NAME, RodaConstants.JOB_PLUGIN))) {
      result.forEach(jobs::add);
    }
    return jobs;
  }

  /**
   * Fails if a job other than a reindex job is running. Clearing an index
   * deletes it by query, which blocks every update of each core until it is
   * applied (#3783), so it must not run while other jobs index. Reindex jobs do
   * not block each other: "Rebuild all indexes" starts one reindex job per
   * entity, each clearing its own index.
   */
  public static void checkNoActiveJobsBeforeClearingIndexes(IndexService index) throws PluginException {
    List<IndexedJob> blocking;
    try {
      blocking = findActiveJobs(index).stream().filter(job -> !isReindexJob(job)).toList();
    } catch (GenericException | RequestNotValidException | IOException e) {
      throw new PluginException("Could not check the running jobs before clearing the index", e);
    }

    if (!blocking.isEmpty()) {
      throw new PluginException("Cannot clear the index while other jobs are running, as clearing it blocks their "
        + "indexing. Wait for these jobs to finish, or stop them, and run the reindex again: " + blocking.stream()
          .map(job -> "'" + job.getName() + "' (" + job.getId() + ")").collect(Collectors.joining(", ")));
    }
  }

  // all reindex plugins, "Rebuild all indexes" included, are in the package of ReindexRodaEntityPlugin
  private static boolean isReindexJob(IndexedJob job) {
    return job.getPlugin() != null
      && job.getPlugin().startsWith(ReindexRodaEntityPlugin.class.getPackageName() + ".");
  }

  public static int getMaxNumberOfJobsInParallel() {
    int defaultMaxNumberOfJobsInParallel = Runtime.getRuntime().availableProcessors() + 1;

    return RodaCoreFactory.getRodaConfiguration().getInt(MAX_JOBS_IN_PARALLEL_PROPERTY,
      defaultMaxNumberOfJobsInParallel);
  }

  public static int getMaxNumberOfLimitedJobsInParallel() {
    int defaultMaxNumberOfLimitedJobsInParallel = 1;

    return RodaCoreFactory.getRodaConfiguration().getInt(MAX_LIMITED_JOBS_IN_PARALLEL_PROPERTY,
      defaultMaxNumberOfLimitedJobsInParallel);
  }

  public static void setNumberOfJobsWorkers(int numberOfJobWorkers) {
    RodaCoreFactory.getRodaConfiguration().setProperty(NUMBER_OF_JOB_WORKERS_PROPERTY, numberOfJobWorkers);
  }

  public static int getNumberOfJobsWorkers() {
    int defaultNumberOfJobsWorkers = Runtime.getRuntime().availableProcessors();
    return RodaCoreFactory.getRodaConfiguration().getInt(NUMBER_OF_JOB_WORKERS_PROPERTY, defaultNumberOfJobsWorkers);
  }

  public static int getNumberOfLimitedJobsWorkers() {
    return RodaCoreFactory.getRodaConfiguration().getInt(NUMBER_OF_LIMITED_JOB_WORKERS_PROPERTY,
      DEFAULT_NUMBER_OF_LIMITED_JOBS_WORKERS);
  }

  /**
   * 20190527 hsilva: this should only be used for tests
   */
  public static int getBlockSize() {
    return RodaCoreFactory.getRodaConfiguration().getInt(BLOCK_SIZE_PROPERTY, DEFAULT_BLOCK_SIZE);
  }

  public static <T extends IsRODAObject> int getBlockSize(Plugin<T> plugin) {
    return RodaCoreFactory.getRodaConfiguration().getInt(BLOCK_SIZE_PROPERTY + "." + plugin.getClass().getName(),
      RodaCoreFactory.getRodaConfiguration().getInt(BLOCK_SIZE_PROPERTY, DEFAULT_BLOCK_SIZE));
  }

  public static void setBlockSize(int blockSize) {
    RodaCoreFactory.getRodaConfiguration().setProperty(BLOCK_SIZE_PROPERTY, blockSize);
  }

  public static int getSyncTimeout() {
    return RodaCoreFactory.getRodaConfiguration().getInt(SYNC_TIMEOUT_PROPERTY, DEFAULT_SYNC_TIMEOUT);
  }

  public static void setSyncTimeout(int syncTimeout) {
    RodaCoreFactory.getRodaConfiguration().setProperty(SYNC_TIMEOUT_PROPERTY, syncTimeout);
  }

  public static void setLockRequestTimeout(int timeout) {
    RodaCoreFactory.getRodaConfiguration().setProperty("core.orchestrator.lock_request_timeout", timeout);
  }

  public static <T extends IsRODAObject> void updateJobState(Plugin<T> plugin, ModelService model, JOB_STATE state,
    Optional<String> stateDetails) {
    try {
      Job jobFromModel = PluginHelper.getJob(plugin, model);
      jobFromModel.setState(state);
      if (stateDetails.isPresent()) {
        if ("".equals(jobFromModel.getStateDetails())) {
          jobFromModel.setStateDetails(stateDetails.get());
        } else {
          jobFromModel.setStateDetails(jobFromModel.getStateDetails() + LINE_SEPARATOR + stateDetails.get());
        }
      }
      if (jobFromModel.isInFinalState()) {
        jobFromModel.setEndDate(new Date());
      }

      model.createOrUpdateJob(jobFromModel);
    } catch (NotFoundException | GenericException | RequestNotValidException | AuthorizationDeniedException e) {
      LOGGER.error("Unable to get or update Job from model", e);
    }
  }

  public static void updateJobState(Job job, ModelService model, JOB_STATE state, Optional<String> stateDetails) {
    try {
      Job jobFromModel = PluginHelper.getJob(job.getId(), model);
      jobFromModel.setState(state);
      if (stateDetails.isPresent()) {
        if ("".equals(job.getStateDetails())) {
          jobFromModel.setStateDetails(stateDetails.get());
        } else {
          jobFromModel.setStateDetails(job.getStateDetails() + LINE_SEPARATOR + stateDetails.get());
        }
      }
      if (jobFromModel.isInFinalState()) {
        jobFromModel.setEndDate(new Date());
      }

      model.createOrUpdateJob(jobFromModel);
    } catch (NotFoundException | GenericException | RequestNotValidException | AuthorizationDeniedException e) {
      LOGGER.error("Unable to get or update Job from model", e);
    }
  }

  public static <T extends IsRODAObject> void updateJobStateDetails(Plugin<T> plugin, ModelService model,
    Optional<String> stateDetails) {
    try {
      Job jobFromModel = PluginHelper.getJob(plugin, model);
      if (stateDetails.isPresent()) {
        if ("".equals(jobFromModel.getStateDetails())) {
          jobFromModel.setStateDetails(stateDetails.get());
        } else {
          jobFromModel.setStateDetails(jobFromModel.getStateDetails() + LINE_SEPARATOR + stateDetails.get());
        }
      }

      model.createOrUpdateJob(jobFromModel);
    } catch (NotFoundException | GenericException | RequestNotValidException | AuthorizationDeniedException e) {
      LOGGER.error("Unable to get or update Job from model", e);
    }
  }

  public static <T extends IsRODAObject> void updateJobObjectsCount(Plugin<T> plugin, ModelService model,
    Long objectsCount) {
    try {
      Job job = PluginHelper.getJob(plugin, model);
      job.getJobStats().setSourceObjectsCount(objectsCount.intValue())
        .setSourceObjectsWaitingToBeProcessed(objectsCount.intValue());

      model.updateJobStats(job);
    } catch (NotFoundException | GenericException | RequestNotValidException | AuthorizationDeniedException e) {
      LOGGER.error("Unable to get or update Job from model", e);
    }
  }

  public static <T extends IsRODAObject> void updateJobInformation(Plugin<T> plugin, ModelService model,
    JobPluginInfo jobPluginInfo) {

    // update job
    try {
      LOGGER.debug("New job completionPercentage: {}", jobPluginInfo.getCompletionPercentage());
      Job job = PluginHelper.getJob(plugin, model);
      job = setJobCounters(job, jobPluginInfo);

      model.updateJobStats(job);
    } catch (NotFoundException | GenericException | RequestNotValidException | AuthorizationDeniedException e) {
      LOGGER.error("Unable to get or update Job from model", e);
    }
  }

  private static Job setJobCounters(Job job, JobPluginInfo jobPluginInfo) {
    JobStats jobStats = job.getJobStats();

    jobStats.setCompletionPercentage(jobPluginInfo.getCompletionPercentage());
    jobStats.setSourceObjectsCount(jobPluginInfo.getSourceObjectsCount());
    jobStats.setSourceObjectsBeingProcessed(jobPluginInfo.getSourceObjectsBeingProcessed());
    jobStats.setSourceObjectsProcessedWithPartialSuccess(jobPluginInfo.getSourceObjectsProcessedWithPartialSuccess());
    jobStats.setSourceObjectsProcessedWithSuccess(jobPluginInfo.getSourceObjectsProcessedWithSuccess());
    jobStats.setSourceObjectsProcessedWithFailure(jobPluginInfo.getSourceObjectsProcessedWithFailure());
    jobStats.setSourceObjectsProcessedWithSkipped(jobPluginInfo.getSourceObjectsProcessedWithSkipped());
    jobStats
      .setSourceObjectsWaitingToBeProcessed(jobStats.getSourceObjectsCount() - jobStats.getSourceObjectsBeingProcessed()
        - jobStats.getSourceObjectsProcessedWithFailure() - jobStats.getSourceObjectsProcessedWithSuccess()
        - jobStats.getSourceObjectsProcessedWithPartialSuccess() - jobStats.getSourceObjectsProcessedWithSkipped());
    jobStats.setOutcomeObjectsWithManualIntervention(jobPluginInfo.getOutcomeObjectsWithManualIntervention());
    return job;
  }

  /**
   * Updates the job state
   */
  public static <T extends IsRODAObject> void updateJobStateAsync(Plugin<T> plugin, JobPriority priority,
    JOB_STATE state, Optional<String> stateDetails) {
    RodaCoreFactory.getPluginOrchestrator().updateJobAsync(plugin,
      (JobPartialUpdate) Messages.newJobStateUpdated(plugin, state, stateDetails).withJobPriority(priority));
  }

  public static <T extends IsRODAObject> void updateJobStateAsync(Plugin<T> plugin, JobPriority priority,
    JOB_STATE state, Throwable throwable) {
    updateJobStateAsync(plugin, priority, state,
      Optional.ofNullable(throwable.getClass().getName() + ": " + throwable.getMessage()));
  }

  public static Job updateJobInTheStateStartedOrCreated(Job job) {
    job.setState(JOB_STATE.FAILED_TO_COMPLETE);
    JobStats jobStats = job.getJobStats();
    jobStats.setSourceObjectsBeingProcessed(0);
    jobStats.setSourceObjectsWaitingToBeProcessed(0);
    jobStats.setSourceObjectsProcessedWithFailure(
      jobStats.getSourceObjectsCount() - jobStats.getSourceObjectsProcessedWithSuccess());
    job.setEndDate(new Date());
    return job;
  }

  public static <T extends IsRODAObject> void setPluginParameters(Plugin<T> plugin, Job job) {
    Map<String, String> parameters = new HashMap<>(job.getPluginParameters());
    parameters.put(RodaConstants.PLUGIN_PARAMS_JOB_ID, job.getId());
    try {
      plugin.setParameterValues(parameters);
    } catch (InvalidParameterException e) {
      LOGGER.error("Error setting plugin parameters", e);
    }
  }

  public static List<AIP> getAIPs(ModelService model, List<String> uuids) throws NotFoundException {
    List<AIP> aipsToReturn = new ArrayList<>();
    if (!uuids.isEmpty()) {
      for (String uuid : uuids) {
        try {
          aipsToReturn.add(model.retrieveAIP(uuid));
        } catch (RODAException | RuntimeException e) {
          LOGGER.error("Error while retrieving AIP from model", e);
        }
      }
    }

    if (aipsToReturn.isEmpty()) {
      throw new NotFoundException("Could not retrieve the AIPs");
    }

    return aipsToReturn;
  }

  public static List<Representation> getRepresentations(ModelService model, IndexService index, List<String> uuids)
    throws NotFoundException {

    if (!uuids.isEmpty()) {
      try {
        List<IndexedRepresentation> retrieve = index.retrieve(IndexedRepresentation.class, uuids, new ArrayList<>());
        List<Representation> representationsToReturn = getRepresentationFromList(model, retrieve);

        if (representationsToReturn.isEmpty()) {
          throw new NotFoundException("Could not retrieve the Representations");
        }

        return representationsToReturn;
      } catch (RODAException | RuntimeException e) {
        LOGGER.error("Error while retrieving representations from index", e);
      }
    }

    throw new NotFoundException("Could not retrieve the Representations");
  }

  private static List<Representation> getRepresentationFromList(ModelService model,
    List<IndexedRepresentation> retrieve)
    throws RequestNotValidException, GenericException, NotFoundException, AuthorizationDeniedException {
    List<Representation> representationsToReturn = new ArrayList<>();
    for (IndexedRepresentation indexedRepresentation : retrieve) {
      representationsToReturn
        .add(model.retrieveRepresentation(indexedRepresentation.getAipId(), indexedRepresentation.getId()));
    }
    return representationsToReturn;
  }

  public static List<File> getFiles(ModelService model, IndexService index, List<String> uuids)
    throws NotFoundException {
    if (!uuids.isEmpty()) {
      try {
        List<IndexedFile> retrieve = index.retrieve(IndexedFile.class, uuids, new ArrayList<>());
        List<File> filesToReturn = getFilesFromList(model, retrieve);

        if (filesToReturn.isEmpty()) {
          throw new NotFoundException("Could not retrieve the Files");
        }

        return filesToReturn;

      } catch (RODAException | RuntimeException e) {
        LOGGER.error("Error while retrieving files from index", e);
      }
    }

    throw new NotFoundException("Could not retrieve the Files");
  }

  private static List<File> getFilesFromList(ModelService model, List<IndexedFile> retrieve)
    throws RequestNotValidException, GenericException, NotFoundException, AuthorizationDeniedException {
    List<File> filesToReturn = new ArrayList<>();
    for (IndexedFile indexedFile : retrieve) {
      filesToReturn.add(model.retrieveFile(indexedFile.getAipId(), indexedFile.getRepresentationId(),
        indexedFile.getPath(), indexedFile.getId()));
    }
    return filesToReturn;
  }

  public static List<RiskIncidence> getRiskIncidences(ModelService model, List<String> uuids) throws NotFoundException {
    List<RiskIncidence> incidencesToReturn = new ArrayList<>();
    if (!uuids.isEmpty()) {
      for (String uuid : uuids) {
        try {
          incidencesToReturn.add(model.retrieveRiskIncidence(uuid));
        } catch (RODAException | RuntimeException e) {
          LOGGER.error("Error while retrieving Risk Incidence from model", e);
        }
      }
    }

    if (incidencesToReturn.isEmpty()) {
      throw new NotFoundException("Could not retrieve the Risk Incidences");
    }

    return incidencesToReturn;
  }

  public static List<Job> getJobs(ModelService model, List<String> uuids) throws NotFoundException {
    List<Job> jobsToReturn = new ArrayList<>();
    if (!uuids.isEmpty()) {
      for (String uuid : uuids) {
        try {
          jobsToReturn.add(model.retrieveJob(uuid));
        } catch (RODAException | RuntimeException e) {
          LOGGER.error("Error while retrieving Job from model", e);
        }
      }
    }

    if (jobsToReturn.isEmpty()) {
      throw new NotFoundException("Could not retrieve the Jobs");
    }

    return jobsToReturn;
  }

  public static List<PreservationMetadata> getRepositoryEvents(ModelService model, List<String> uuids)
    throws NotFoundException {
    List<PreservationMetadata> eventsToReturn = new ArrayList<>();
    if (!uuids.isEmpty()) {
      for (String uuid : uuids) {
        try {
          eventsToReturn
            .add(model.retrievePreservationMetadata(uuid, PreservationMetadata.PreservationMetadataType.EVENT));
        } catch (RuntimeException e) {
          LOGGER.error("Error while retrieving repository event from model", e);
        }
      }
    }

    if (eventsToReturn.isEmpty()) {
      throw new NotFoundException("Could not retrieve the repository events");
    }

    return eventsToReturn;
  }

  public static List<PreservationMetadata> getPreservationAgents(ModelService model, List<String> uuids)
    throws NotFoundException {
    List<PreservationMetadata> agentsToReturn = new ArrayList<>();
    if (!uuids.isEmpty()) {
      for (String uuid : uuids) {
        try {
          agentsToReturn
            .add(model.retrievePreservationMetadata(uuid, PreservationMetadata.PreservationMetadataType.AGENT));
        } catch (RuntimeException e) {
          LOGGER.error("Error while retrieving preservation agent from model", e);
        }
      }
    }

    if (agentsToReturn.isEmpty()) {
      throw new NotFoundException("Could not retrieve the preservation agents");
    }

    return agentsToReturn;
  }

  public static List<DIP> getDIPs(ModelService model, List<String> uuids) throws NotFoundException {
    List<DIP> dipsToReturn = new ArrayList<>();
    if (!uuids.isEmpty()) {
      for (String uuid : uuids) {
        try {
          dipsToReturn.add(model.retrieveDIP(uuid));
        } catch (RODAException | RuntimeException e) {
          LOGGER.error("Error while retrieving DIP from model", e);
        }
      }
    }

    if (dipsToReturn.isEmpty()) {
      throw new NotFoundException("Could not retrieve the DIPs");
    }

    return dipsToReturn;
  }

  public static List<RepresentationInformation> getRepresentationInformations(final ModelService model,
    final List<String> uuids) throws NotFoundException {
    final List<RepresentationInformation> representationInformationsToReturn = new ArrayList<>();
    if (!uuids.isEmpty()) {
      for (String uuid : uuids) {
        try {
          representationInformationsToReturn.add(model.retrieveRepresentationInformation(uuid));
        } catch (RODAException | RuntimeException e) {
          LOGGER.error("Error while retrieving Representation Information from model", e);
        }
      }
    }

    if (representationInformationsToReturn.isEmpty()) {
      throw new NotFoundException("Could not retrieve the Representation Informations");
    }

    return representationInformationsToReturn;
  }

  public static List<Risk> getRisks(final ModelService model, final List<String> uuids) throws NotFoundException {
    final List<Risk> risksToReturn = new ArrayList<>();
    if (!uuids.isEmpty()) {
      for (String uuid : uuids) {
        try {
          risksToReturn.add(model.retrieveRisk(uuid));
        } catch (RODAException | RuntimeException e) {
          LOGGER.error("Error while retrieving Risk from model", e);
        }
      }
    }

    if (risksToReturn.isEmpty()) {
      throw new NotFoundException("Could not retrieve the Risks");
    }

    return risksToReturn;
  }

  public static <T extends IsRODAObject> List<T> getObjectsFromUUID(ModelService model, IndexService index,
    Class<T> objectClass, List<String> uuids) throws NotFoundException, GenericException, RequestNotValidException {
    if (AIP.class.equals(objectClass)) {
      return (List<T>) getAIPs(model, uuids);
    } else if (Representation.class.equals(objectClass)) {
      return (List<T>) getRepresentations(model, index, uuids);
    } else if (File.class.equals(objectClass)) {
      return (List<T>) getFiles(model, index, uuids);
    } else if (RiskIncidence.class.equals(objectClass)) {
      return (List<T>) getRiskIncidences(model, uuids);
    } else if (Job.class.equals(objectClass)) {
      return (List<T>) getJobs(model, uuids);
    } else if (IndexedPreservationEvent.class.equals(objectClass)) {
      return (List<T>) getRepositoryEvents(model, uuids);
    } else if (IndexedPreservationAgent.class.equals(objectClass)) {
      return (List<T>) getPreservationAgents(model, uuids);
    } else if (DIP.class.equals(objectClass)) {
      return (List<T>) getDIPs(model, uuids);
    } else if (RepresentationInformation.class.equals(objectClass)) {
      return (List<T>) getRepresentationInformations(model, uuids);
    } else if (Risk.class.equals(objectClass)) {
      return (List<T>) getRisks(model, uuids);
    } else {
      return getObjectsFromIndex(index, objectClass, uuids);
    }
  }

  public static <T extends IsRODAObject, T1 extends IsIndexed> List<T> getObjectsFromIndexObjects(ModelService model,
    Class<T> objectClass, List<T1> indexObjects)
    throws NotFoundException, GenericException, RequestNotValidException, AuthorizationDeniedException {
    if (AIP.class.equals(objectClass)) {
      return (List<T>) getAIPs(model, indexObjects.stream().map(e -> e.getUUID()).collect(Collectors.toList()));
    } else if (Representation.class.equals(objectClass)) {
      return (List<T>) getRepresentationFromList(model, (List<IndexedRepresentation>) indexObjects);
    } else if (File.class.equals(objectClass)) {
      return (List<T>) getFilesFromList(model, (List<IndexedFile>) indexObjects);
    } else {
      return (List<T>) indexObjects;
    }
  }

  public static <T extends IsRODAObject> List<T> getObjectsFromIndex(IndexService index, Class<T> objectClass,
    List<String> uuids) throws NotFoundException, GenericException, RequestNotValidException {
    List<T> ret = (List<T>) index.retrieve((Class<IsIndexed>) objectClass, uuids, new ArrayList<>());
    if (ret.isEmpty()) {
      throw new NotFoundException("Could not retrieve the " + objectClass.getSimpleName());
    }
    return ret;
  }

  public static Class<IsRODAObject> getSelectedClassFromString(String selectedClass) throws GenericException {
    try {
      Class<?> clazz = Class.forName(selectedClass);
      if (IsRODAObject.class.isAssignableFrom(clazz)) {
        return (Class<IsRODAObject>) clazz;
      } else {
        throw new GenericException("Error while getting class from string");
      }
    } catch (ClassNotFoundException e) {
      throw new GenericException("Error while getting class from string");
    }
  }

  public static Class<IsIndexed> getIsIndexedSelectedClassFromString(String selectedClass) throws GenericException {
    try {
      Class<?> clazz = Class.forName(selectedClass);
      if (IsIndexed.class.isAssignableFrom(clazz)) {
        try {
          return (Class<IsIndexed>) clazz;
        } catch (ClassCastException e) {
          LOGGER.error("Error while casting class to IsIndexed", e);
          // do nothing and let exception in the end of the method be thrown
        }
      }
    } catch (ClassNotFoundException e) {
      // do nothing and let exception in the end of the method be thrown
      LOGGER.error("Class not found", e);
    }

    throw new GenericException("Error while getting class from string");
  }

  public static IterableIndexResult<IndexedJob> findUnfinishedJobs(IndexService index)
    throws GenericException, RequestNotValidException {
    Filter filter = new Filter(new OneOfManyFilterParameter(RodaConstants.JOB_STATE, Job.nonFinalStateList()));
    return index.findAll(IndexedJob.class, filter, Collections.emptyList());
  }

  public static void cleanJobObjects(String jobId, ModelService model, IndexService index) {
    if (RodaCoreFactory.getNodeType() == NodeType.PRIMARY) {
      // find all AIPs that should be removed
      Filter filter = new Filter();
      // FIXME 20161128 hsilva: perhaps we should avoid ghosts???
      // FIXME 20170308 nvieira: it should rollback if job is update
      filter.add(new SimpleFilterParameter(RodaConstants.INGEST_JOB_ID, jobId));
      filter.add(new OneOfManyFilterParameter(RodaConstants.AIP_STATE,
        Arrays.asList(AIPState.CREATED.toString(), AIPState.INGEST_PROCESSING.toString())));

      try (IterableIndexResult<IndexedAIP> result = index.findAll(IndexedAIP.class, filter, false,
        Arrays.asList(RodaConstants.INDEX_UUID))) {

        for (IndexedAIP aip : result) {
          String aipId = aip.getUUID();
          try {
            LOGGER.info("Deleting AIP {} during job {} cleanup", aipId, jobId);
            model.deleteAIP(aipId);
          } catch (RequestNotValidException | NotFoundException | GenericException | AuthorizationDeniedException e) {
            LOGGER.error("Error deleting AIP {} during job {} cleanup", aipId, jobId, e);
          }
        }
      } catch (IOException | GenericException | RequestNotValidException e) {
        LOGGER.error("Error getting AIP iterator when cleaning job objects", e);
      }
    }
  }

  public static void createJobWorkingDirectory(String jobId) {
    Path path = RodaCoreFactory.getWorkingDirectory().resolve(jobId);
    try {
      Files.createDirectory(path);
    } catch (IOException e) {
      LOGGER.error("Error while creating job working directory (path='{}')", path);
    }
  }

  public static void deleteJobWorkingDirectory(String jobId) {
    Path path = RodaCoreFactory.getWorkingDirectory().resolve(jobId);
    try {
      FSUtils.deletePath(path);
    } catch (NotFoundException | GenericException e) {
      LOGGER.error("Error while deleting job working directory (path='{}')", path);
    }
  }

  public static void createJobAttachment(String jobId, Path input)
    throws AuthorizationDeniedException, RequestNotValidException, NotFoundException, GenericException {
    ModelService model = RodaCoreFactory.getModelService();
    Path path = RodaCoreFactory.getJobAttachmentsDirectoryPath().resolve(jobId);
    try {
      Files.createDirectory(path);
      Path output = path.resolve(input.getFileName());
      FSUtils.copy(input, output, true);
      Job job = model.retrieveJob(jobId);
      job.addAttachment(output.getFileName().toString());
      model.createOrUpdateJob(job);
    } catch (IOException e) {
      LOGGER.error("Error while creating job attachments directory (path='{}')", path);
    } catch (AlreadyExistsException e) {
      // do nothing
    }
  }

  public static HashMap<String, SelectedItems<?>> splitInstancesItems(SelectedItems<?> selectedItems)
    throws NotFoundException, GenericException, RequestNotValidException {
    IndexService index = RodaCoreFactory.getIndexService();
    HashMap<String, SelectedItems<?>> instancesItems = new HashMap<>();

    if (selectedItems instanceof SelectedItemsList) {
      SelectedItemsList<?> items = (SelectedItemsList<?>) selectedItems;

      List<String> idsList = items.getIds();
      String itemsClass = items.getSelectedClass();

      for (String id : idsList) {
        if (itemsClass.equals(IndexedFile.class.getName())) {
          IndexedFile indexedFile = index.retrieve(IndexedFile.class, id, Collections.emptyList());
          addItemToInstancesItems(instancesItems, itemsClass, id, indexedFile.getInstanceId());
        } else if (itemsClass.equals(IndexedRepresentation.class.getName())) {
          IndexedRepresentation indexedRepresentation = index.retrieve(IndexedRepresentation.class, id,
            Collections.emptyList());
          addItemToInstancesItems(instancesItems, itemsClass, id, indexedRepresentation.getInstanceId());
        } else if (itemsClass.equals(IndexedAIP.class.getName())) {
          IndexedAIP indexedAIP = index.retrieve(IndexedAIP.class, id, Collections.emptyList());
          addItemToInstancesItems(instancesItems, itemsClass, id, indexedAIP.getInstanceId());
        } else {
          addItemToInstancesItems(instancesItems, itemsClass, id, RODAInstanceUtils.getLocalInstanceIdentifier());
        }
      }
    } else {
      // TODO tfraga: change this logic
      instancesItems.put(null, selectedItems);
    }

    return instancesItems;
  }

  private static void addItemToInstancesItems(HashMap<String, SelectedItems<?>> instancesItems, String itemsClass,
    String id, String instanceId) {
    SelectedItemsList<? extends IsRODAObject> items = (SelectedItemsList<?>) instancesItems.get(instanceId);

    if (items == null) {
      items = new SelectedItemsList<>();
      items.setSelectedClass(itemsClass);
      List<String> list = items.getIds();
      list.add(id);
      items.setIds(list);
      instancesItems.put(instanceId, items);
    } else {
      List<String> list = items.getIds();
      list.add(id);
      items.setIds(list);
      instancesItems.replace(instanceId, items);
    }
  }
}
