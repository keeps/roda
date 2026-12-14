/**
 * The contents of this file are subject to the license and copyright
 * detailed in the LICENSE file at the root of the source
 * tree and available online at
 *
 * https://github.com/keeps/roda
 */
package org.roda.wui.api.v2.controller;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.roda.core.RodaCoreFactory;
import org.roda.core.common.SelectedItemsUtils;
import org.roda.core.data.common.RodaConstants;
import org.roda.core.data.exceptions.AuthorizationDeniedException;
import org.roda.core.data.exceptions.GenericException;
import org.roda.core.data.exceptions.JobAlreadyStartedException;
import org.roda.core.data.exceptions.JobStateNotPendingException;
import org.roda.core.data.exceptions.NotFoundException;
import org.roda.core.data.exceptions.RODAException;
import org.roda.core.data.exceptions.RequestNotValidException;
import org.roda.core.data.v2.StreamResponse;
import org.roda.core.data.v2.generics.LongResponse;
import org.roda.core.data.v2.generics.StringResponse;
import org.roda.core.data.v2.generics.select.SelectedItemsListRequest;
import org.roda.core.data.v2.generics.select.SelectedItemsNoneRequest;
import org.roda.core.data.v2.generics.select.SelectedItemsRequest;
import org.roda.core.data.v2.index.CountRequest;
import org.roda.core.data.v2.index.FindRequest;
import org.roda.core.data.v2.index.IndexResult;
import org.roda.core.data.v2.index.IsIndexed;
import org.roda.core.data.v2.index.SuggestRequest;
import org.roda.core.data.v2.index.select.SelectedItems;
import org.roda.core.data.v2.ip.Permissions.PermissionType;
import org.roda.core.data.v2.jobs.CreateJobRequest;
import org.roda.core.data.v2.jobs.IndexedJob;
import org.roda.core.data.v2.jobs.Job;
import org.roda.core.data.v2.jobs.JobParallelism;
import org.roda.core.data.v2.jobs.JobPriority;
import org.roda.core.data.v2.jobs.JobUserDetails;
import org.roda.core.data.v2.jobs.Jobs;
import org.roda.core.data.v2.jobs.PluginInfo;
import org.roda.core.data.v2.jobs.PluginInfoRequest;
import org.roda.core.data.v2.jobs.Report;
import org.roda.core.data.v2.jobs.Reports;
import org.roda.core.data.v2.log.LogEntryState;
import org.roda.core.data.v2.user.User;
import org.roda.core.model.ModelService;
import org.roda.core.model.utils.UserUtility;
import org.roda.core.plugins.orchestrate.JobsHelper;
import org.roda.core.security.ObjectAccess;
import org.roda.wui.api.v2.exceptions.RESTException;
import org.roda.wui.api.v2.exceptions.model.ErrorResponseMessage;
import org.roda.wui.api.v2.services.IndexService;
import org.roda.wui.api.v2.services.JobService;
import org.roda.wui.api.v2.services.TransferredResourceService;
import org.roda.wui.api.v2.utils.ApiUtils;
import org.roda.wui.api.v2.utils.CommonServicesUtils;
import org.roda.wui.api.v2.utils.ExtraMediaType;
import org.roda.wui.client.common.utils.JobUtils;
import org.roda.wui.client.services.JobsRestService;
import org.roda.wui.common.ControllerAssistant;
import org.roda.wui.common.RequestControllerAssistant;
import org.roda.wui.common.model.RequestContext;
import org.roda.wui.common.utils.RequestUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;

/**
 * @author António Lindo <alindo@keep.pt>
 */

@RestController
@RequestMapping(path = "/api/v2/jobs")
public class JobsController implements JobsRestService, Exportable {
  @Autowired
  HttpServletRequest request;

  @Autowired
  JobService jobService;

  @Autowired
  IndexService indexService;

  @Autowired
  TransferredResourceService transferredResourceService;

  @Autowired
  RequestHandler requestHandler;

  @Override
  public Job getJobFromModel(String jobId) {
    final ControllerAssistant controllerAssistant = new ControllerAssistant() {};
    RequestContext requestContext = RequestUtils.parseHTTPRequest(request);
    LogEntryState state = LogEntryState.SUCCESS;

    try {
      // check user permissions
      controllerAssistant.checkRoles(requestContext.getUser());
      checkVisibleJob(requestContext.getUser(), jobId);

      // delegate
      return jobService.getJobFromModel(jobId);
    } catch (AuthorizationDeniedException e) {
      state = LogEntryState.UNAUTHORIZED;
      throw new RESTException(e);
    } catch (NotFoundException | RequestNotValidException | GenericException e) {
      state = LogEntryState.FAILURE;
      throw new RESTException(e);
    } finally {
      // register action
      controllerAssistant.registerAction(requestContext, state, RodaConstants.CONTROLLER_JOB_ID_PARAM, jobId);
    }
  }

  @Override
  public StringResponse obtainJobCommand(@RequestBody Job job) {
    String path = request.getRequestURL().toString().split("/api")[0];
    return new StringResponse(jobService.buildCurlCommand(path, job));
  }

  @Override
  public Job createJob(@RequestBody CreateJobRequest jobRequest) {
    ControllerAssistant controllerAssistant = new ControllerAssistant() {};
    RequestContext requestContext = RequestUtils.parseHTTPRequest(request);
    LogEntryState state = LogEntryState.SUCCESS;

    try {
      Class<? extends IsIndexed> sourceObjectsClass = null;
      if (!(jobRequest.getSourceObjects() instanceof SelectedItemsNoneRequest)) {
        sourceObjectsClass = SelectedItemsUtils.parseClass(jobRequest.getSourceObjectsClass());
      }
      SelectedItems<?> sourceObjects = CommonServicesUtils.convertSelectedItems(jobRequest.getSourceObjects(),
        sourceObjectsClass);
      Job job = JobUtils.createJob(jobRequest.getName(), JobPriority.valueOf(jobRequest.getPriority()),
        JobParallelism.valueOf(jobRequest.getParallelism()), sourceObjects, jobRequest.getPlugin(),
        jobRequest.getPluginParameters());
      // validate input and set missing information when possible
      jobService.validateAndSetJobInformation(requestContext.getUser(), job);
      // check user permissions
      User user = requestContext.getUser();
      if (JobsHelper.isRestricted(user)) {
        controllerAssistant.checkRoles(user, JobsHelper.aliasOf(job.getPlugin()));
        job.setRestricted(true);
        job.setPermissions(JobsHelper.creatorPermissions(user));
      } else {
        controllerAssistant.checkRoles(user);
      }

      return jobService.createJob(job, true);
    } catch (AuthorizationDeniedException e) {
      state = LogEntryState.UNAUTHORIZED;
      throw new RESTException(e);
    } catch (GenericException | JobAlreadyStartedException | NotFoundException | RequestNotValidException e) {
      state = LogEntryState.FAILURE;
      throw new RESTException(e);
    } finally {
      // register action
      controllerAssistant.registerAction(requestContext, state, RodaConstants.CONTROLLER_JOB_CREATE_REQUEST,
        jobRequest);
    }
  }

  @PostMapping(path = "/ingest", consumes = MediaType.MULTIPART_FORM_DATA_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(summary = "Create ingest job from an uploaded SIP", description = "Uploads a SIP to the transfer area and creates an ingest job for it in a single call. "
    + "Requires permission to create jobs and to create transferred resources. "
    + "The optional webhook receives an HTTP POST with the job as JSON when the job finishes (or only when it fails, if the ingest parameter "
    + "'parameter.notification_when_failed' is true). The webhook must match one of the origins configured in "
    + "'core.notification.webhook.allowed_destinations' and must not resolve to an internal address; otherwise the request is rejected. "
    + "Without auto-accept, the job finishes with the AIPs waiting for appraisal.", responses = {
      @ApiResponse(responseCode = "201", description = "Ingest job created", content = @Content(schema = @Schema(implementation = Job.class))),
      @ApiResponse(responseCode = "400", description = "Invalid webhook, plugin or parameters; nothing was stored", content = @Content(schema = @Schema(implementation = ErrorResponseMessage.class))),
      @ApiResponse(responseCode = "409", description = "Already exists", content = @Content(schema = @Schema(implementation = ErrorResponseMessage.class)))})
  public Job createIngestJob(
    @Parameter(content = @Content(mediaType = "multipart/form-data", schema = @Schema(implementation = MultipartFile.class)), description = "The SIP file") @RequestPart(value = "resource") MultipartFile resource,
    @Parameter(description = "Folder of the transfer area where the SIP is stored (defaults to the root)") @RequestParam(name = "parent-uuid", required = false) String parentUUID,
    @Parameter(description = "Ingest plugin id (defaults to org.roda.core.plugins.base.ingest.v2.ConfigurableIngestPlugin)") @RequestParam(name = "plugin", required = false) String plugin,
    @Parameter(description = "Ingest plugin parameters, as a JSON object with string values (e.g. {\"parameter.do_auto_accept\": \"true\"})") @RequestParam(name = "parameters", required = false) String parameters,
    @Parameter(description = "URL called when the ingest job finishes") @RequestParam(name = "webhook", required = false) String webhook,
    @Parameter(description = "Job name (defaults to \"API Ingest workflow\")") @RequestParam(name = "name", required = false) String name) {

    return requestHandler.processRequest(new RequestHandler.RequestProcessor<Job>() {
      @Override
      public Job process(RequestContext requestContext, RequestControllerAssistant controllerAssistant)
        throws RODAException, RESTException, IOException {
        String fileName = resource.getOriginalFilename();
        controllerAssistant.setParameters(RodaConstants.CONTROLLER_NAME_PARAM, name,
          RodaConstants.CONTROLLER_JOB_PLUGIN_PARAM, plugin, RodaConstants.CONTROLLER_JOB_PLUGIN_PARAMETERS_PARAM,
          parameters, RodaConstants.CONTROLLER_JOB_WEBHOOK_PARAM, webhook, RodaConstants.CONTROLLER_PATH_PARAM,
          parentUUID, RodaConstants.CONTROLLER_FILENAME_PARAM, fileName);
        // this method's roles cover the job creation; storing the SIP needs the same roles as uploading it directly
        if (!UserUtility.hasPermissions(requestContext.getUser(),
          RodaConstants.PERMISSION_METHOD_CREATE_TRANSFERRED_RESOURCE_FILE)) {
          throw new AuthorizationDeniedException("The user '" + requestContext.getUser().getId()
            + "' does not have all needed permissions to create a transferred resource");
        }
        Job job = transferredResourceService.createTransferredResourceAndIngest(requestContext.getUser(), parentUUID,
          fileName, resource.getInputStream(), plugin, parameters, webhook, name);
        controllerAssistant.setRelatedObjectId(job.getId());
        controllerAssistant.addParameters(RodaConstants.CONTROLLER_JOB_ID_PARAM, job.getId());
        return job;
      }
    });
  }

  @Override
  public Void stopJob(String jobId) {
    ControllerAssistant controllerAssistant = new ControllerAssistant() {};
    RequestContext requestContext = RequestUtils.parseHTTPRequest(request);
    LogEntryState state = LogEntryState.SUCCESS;

    try {
      // check user permissions
      controllerAssistant.checkRoles(requestContext.getUser());
      // delegate
      jobService.stopJob(jobId);
    } catch (AuthorizationDeniedException e) {
      state = LogEntryState.UNAUTHORIZED;
      throw new RESTException(e);
    } catch (GenericException | NotFoundException | RequestNotValidException e) {
      state = LogEntryState.FAILURE;
      throw new RESTException(e);
    } finally {
      // register action
      controllerAssistant.registerAction(requestContext, state, RodaConstants.CONTROLLER_JOB_ID_PARAM, jobId);
    }
    return null;
  }

  @Override
  public Jobs approveJob(SelectedItemsRequest selectedJobs) {
    ControllerAssistant controllerAssistant = new ControllerAssistant() {};
    RequestContext requestContext = RequestUtils.parseHTTPRequest(request);
    LogEntryState state = LogEntryState.SUCCESS;
    ModelService model = RodaCoreFactory.getModelService();

    Jobs jobs = new Jobs();

    try {
      if (selectedJobs instanceof SelectedItemsListRequest jobsList) {
        for (String id : jobsList.getIds()) {
          Job job = model.retrieveJob(id);
          if (job.getState().equals(Job.JOB_STATE.PENDING_APPROVAL)) {
            // validate input and set missing information when possible
            jobService.validateJobInformation(job);

            // check user permissions
            controllerAssistant.checkRoles(requestContext.getUser());

            Job retrievedJob = model.retrieveJob(job.getId());

            JobUserDetails jobUserDetails = jobService.buildJobUserDetails(requestContext.getUser());
            retrievedJob.getJobUsersDetails().add(jobUserDetails);
            model.createOrUpdateJob(retrievedJob);

            // delegate
            jobs.addJob(jobService.startJob(job.getId()));
          }
        }
      }
    } catch (AuthorizationDeniedException e) {
      state = LogEntryState.UNAUTHORIZED;
      throw new RESTException(e);
    } catch (GenericException | JobAlreadyStartedException | JobStateNotPendingException | NotFoundException
      | RequestNotValidException e) {
      state = LogEntryState.FAILURE;
      throw new RESTException(e);
    } finally {
      // register action
      controllerAssistant.registerAction(requestContext, state, RodaConstants.CONTROLLER_SELECTED_ITEMS_PARAM,
        selectedJobs);
    }

    return jobs;
  }

  @Override
  public Jobs rejectJob(SelectedItemsRequest selectedJobs, String details) {
    ControllerAssistant controllerAssistant = new ControllerAssistant() {};
    RequestContext requestContext = RequestUtils.parseHTTPRequest(request);
    LogEntryState state = LogEntryState.SUCCESS;
    ModelService model = RodaCoreFactory.getModelService();

    Jobs jobs = new Jobs();
    try {
      if (selectedJobs instanceof SelectedItemsListRequest jobsList) {
        for (String id : jobsList.getIds()) {
          Job job = model.retrieveJob(id);
          if (job.getState().equals(Job.JOB_STATE.PENDING_APPROVAL)) {
            // validate input and set missing information when possible
            jobService.validateJobInformation(job);

            // check user permissions
            controllerAssistant.checkRoles(requestContext.getUser());

            // delegate
            jobs.addJob(jobService.rejectJob(job, details));
          }
        }
      }
    } catch (AuthorizationDeniedException e) {
      state = LogEntryState.UNAUTHORIZED;
      throw new RESTException(e);
    } catch (GenericException | JobStateNotPendingException | NotFoundException | RequestNotValidException e) {
      state = LogEntryState.FAILURE;
      throw new RESTException(e);
    } finally {
      // register action
      controllerAssistant.registerAction(requestContext, state, RodaConstants.CONTROLLER_SELECTED_ITEMS_PARAM,
        selectedJobs);
    }
    return jobs;
  }

  @Override
  public Reports listJobReports(String jobId, boolean justFailed, String start, String limit) {
    ControllerAssistant controllerAssistant = new ControllerAssistant() {};
    RequestContext requestContext = RequestUtils.parseHTTPRequest(request);
    LogEntryState state = LogEntryState.SUCCESS;

    try {
      // check user permissions
      controllerAssistant.checkRoles(requestContext.getUser());
      checkVisibleJob(requestContext.getUser(), jobId);
      // delegate action to controller
      return jobService.getJobReportsFromIndexResult(requestContext.getUser(), jobId, justFailed, start, limit,
        new ArrayList<>());
    } catch (AuthorizationDeniedException e) {
      state = LogEntryState.UNAUTHORIZED;
      throw new RESTException(e);
    } catch (GenericException | RequestNotValidException | NotFoundException e) {
      state = LogEntryState.FAILURE;
      throw new RESTException(e);
    } finally {
      // register action
      controllerAssistant.registerAction(requestContext, state, RodaConstants.CONTROLLER_JOB_ID_PARAM, jobId,
        RodaConstants.CONTROLLER_JOB_JUST_FAILED_PARAM, justFailed, RodaConstants.CONTROLLER_START_PARAM, start,
        RodaConstants.CONTROLLER_LIMIT_PARAM, limit);
    }
  }

  @Override
  public Report getJobReport(String jobId, String jobReportId, String localeString) {
    ControllerAssistant controllerAssistant = new ControllerAssistant() {};
    RequestContext requestContext = RequestUtils.parseHTTPRequest(request);
    LogEntryState state = LogEntryState.SUCCESS;

    try {
      // check permissions
      controllerAssistant.checkRoles(requestContext.getUser());
      ModelService model = RodaCoreFactory.getModelService();

      return jobService.translateReports(model.retrieveJobReport(jobId, jobReportId), localeString);
    } catch (AuthorizationDeniedException e) {
      state = LogEntryState.UNAUTHORIZED;
      throw new RESTException(e);
    } catch (GenericException | NotFoundException | RequestNotValidException e) {
      state = LogEntryState.FAILURE;
      throw new RESTException(e);
    } finally {
      // register action
      controllerAssistant.registerAction(requestContext, state, RodaConstants.CONTROLLER_JOB_ID_PARAM, jobId,
        RodaConstants.CONTROLLER_JOB_REPORT_ID_PARAM, jobReportId);
    }
  }

  @GetMapping(path = "/{id}/attachment/{attachment-id}", produces = ExtraMediaType.APPLICATION_ZIP)
  @Operation(summary = "Gets the Job attachment", description = "Gets the attachments of a job", responses = {
    @ApiResponse(responseCode = "200", description = "OK", content = @Content(schema = @Schema(implementation = Job.class))),
    @ApiResponse(responseCode = "404", description = "Not found", content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponseMessage.class)))})
  public ResponseEntity<StreamingResponseBody> retrieveJobAttachment(
    @Parameter(description = "The ID of the existing job", required = true) @PathVariable(name = "id") String id,
    @Parameter(description = "The ID of the existing attachment", required = true) @PathVariable(name = "attachment-id") String attachmentId,
    WebRequest webRequest) {

    ControllerAssistant controllerAssistant = new ControllerAssistant() {};
    RequestContext requestContext = RequestUtils.parseHTTPRequest(request);
    LogEntryState state = LogEntryState.SUCCESS;

    try {
      // check permissions
      controllerAssistant.checkRoles(requestContext.getUser());
      checkVisibleJob(requestContext.getUser(), id);

      StreamResponse streamResponse = jobService.retrieveJobAttachment(id, attachmentId);
      return ApiUtils.okResponse(streamResponse, webRequest);
    } catch (AuthorizationDeniedException e) {
      state = LogEntryState.UNAUTHORIZED;
      throw new RESTException(e);
    } catch (NotFoundException | GenericException | RequestNotValidException e) {
      state = LogEntryState.FAILURE;
      throw new RESTException(e);
    } finally {
      // register action
      controllerAssistant.registerAction(requestContext, state, RodaConstants.CONTROLLER_JOB_ID_PARAM, id,
        RodaConstants.CONTROLLER_JOB_ATTACHMENT_ID_PARAM, attachmentId);
    }
  }

  @Override
  public List<PluginInfo> getJobPluginInfo(@RequestBody PluginInfoRequest pluginInfoRequest, String localeString) {
    return jobService.getJobPluginInfo(pluginInfoRequest, localeString);
  }

  @Override
  public IndexedJob findByUuid(String uuid, String localeString) {
    IndexedJob job = indexService.retrieve(IndexedJob.class, uuid, new ArrayList<>());
    try {
      checkVisibleJob(RequestUtils.parseHTTPRequest(request).getUser(), uuid);
    } catch (RODAException e) {
      throw new RESTException(e);
    }
    return job;
  }

  private void checkVisibleJob(User user, String jobId)
    throws AuthorizationDeniedException, RequestNotValidException, GenericException, NotFoundException {
    if (JobsHelper.isRestricted(user)) {
      ObjectAccess.check(user, RodaCoreFactory.getModelService().retrieveJob(jobId), PermissionType.READ);
    }
  }

  @Override
  public IndexResult<IndexedJob> find(@RequestBody FindRequest findRequest, String localeString) {
    return indexService.find(IndexedJob.class, findRequest, localeString);
  }

  @Override
  public LongResponse count(@RequestBody CountRequest countRequest) {
    RequestContext requestContext = RequestUtils.parseHTTPRequest(request);
    if (UserUtility.hasPermissions(requestContext.getUser(), RodaConstants.PERMISSION_METHOD_FIND_JOB)) {
      return new LongResponse(indexService.count(IndexedJob.class, countRequest));
    } else {
      return new LongResponse(-1L);
    }
  }

  @Override
  public List<String> suggest(SuggestRequest suggestRequest) {
    return indexService.suggest(suggestRequest, IndexedJob.class);
  }

  @Override
  public ResponseEntity<StreamingResponseBody> exportToCSV(String findRequestString) {
    // delegate
    return ApiUtils.okResponse(indexService.exportToCSV(findRequestString, IndexedJob.class));
  }
}
