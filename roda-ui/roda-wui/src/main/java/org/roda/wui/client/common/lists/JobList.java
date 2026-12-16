/**
 * The contents of this file are subject to the license and copyright
 * detailed in the LICENSE file at the root of the source
 * tree and available online at
 *
 * https://github.com/keeps/roda
 */
package org.roda.wui.client.common.lists;

import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.roda.core.data.common.RodaConstants;
import org.roda.core.data.v2.index.sort.Sorter;
import org.roda.core.data.v2.jobs.IndexedJob;
import org.roda.wui.client.common.lists.utils.AsyncTableCell;
import org.roda.wui.client.common.lists.utils.AsyncTableCellOptions;
import org.roda.wui.client.common.lists.utils.TooltipTextColumn;
import org.roda.wui.client.common.utils.HtmlSnippetUtils;
import org.roda.wui.common.client.tools.Humanize;
import org.roda.wui.common.client.tools.Humanize.DHMSFormat;

import com.google.gwt.cell.client.DateCell;
import com.google.gwt.cell.client.SafeHtmlCell;
import com.google.gwt.core.client.GWT;
import com.google.gwt.dom.client.Style;
import com.google.gwt.i18n.client.DateTimeFormat;
import com.google.gwt.safehtml.shared.SafeHtml;
import com.google.gwt.safehtml.shared.SafeHtmlBuilder;
import com.google.gwt.safehtml.shared.SafeHtmlUtils;
import com.google.gwt.user.cellview.client.CellTable;
import com.google.gwt.user.cellview.client.Column;
import com.google.gwt.user.cellview.client.ColumnSortList;
import com.google.gwt.user.cellview.client.ColumnSortList.ColumnSortInfo;
import com.google.gwt.user.cellview.client.TextColumn;

import config.i18n.client.ClientMessages;

/**
 *
 * @author Luis Faria <lfaria@keep.pt>
 *
 */
public class JobList extends AsyncTableCell<IndexedJob> {

  private static final ClientMessages messages = GWT.create(ClientMessages.class);

  private Column<IndexedJob, String> nameColumn;
  private TextColumn<IndexedJob> usernameColumn;
  private Column<IndexedJob, Date> startDateColumn;
  private TextColumn<IndexedJob> durationColumn;
  private Column<IndexedJob, SafeHtml> statusColumn;
  private TextColumn<IndexedJob> progressColumn;
  private TextColumn<IndexedJob> objectsTotalCountColumn;
  private Column<IndexedJob, SafeHtml> objectsSuccessCountColumn;
  private Column<IndexedJob, SafeHtml> objectsPartialSuccessCountColumn;
  private Column<IndexedJob, SafeHtml> objectsFailureCountColumn;
  private Column<IndexedJob, SafeHtml> objectsSkippedCountColumn;

  private static final List<String> fieldsToReturn = Arrays.asList(RodaConstants.INDEX_UUID, RodaConstants.JOB_NAME,
    RodaConstants.JOB_USERNAME, RodaConstants.JOB_START_DATE, RodaConstants.JOB_END_DATE, RodaConstants.JOB_STATE,
    RodaConstants.JOB_SCHEDULE_INFO, RodaConstants.JOB_SOURCE_OBJECTS_COUNT,
    RodaConstants.JOB_SOURCE_OBJECTS_PROCESSED_WITH_SUCCESS,
    RodaConstants.JOB_SOURCE_OBJECTS_PROCESSED_WITH_PARTIAL_SUCCESS,
    RodaConstants.JOB_SOURCE_OBJECTS_PROCESSED_WITH_FAILURE, RodaConstants.JOB_SOURCE_OBJECTS_PROCESSED_WITH_SKIPPED,
    RodaConstants.JOB_COMPLETION_PERCENTAGE, RodaConstants.JOB_PLUGIN);

  @Override
  protected void adjustOptions(AsyncTableCellOptions<IndexedJob> options) {
    options.withFieldsToReturn(fieldsToReturn);
  }

  @Override
  protected void configureDisplay(CellTable<IndexedJob> display) {
    nameColumn = new TooltipTextColumn<IndexedJob>() {

      @Override
      public String getValue(IndexedJob job) {
        return job != null ? job.getName() : null;
      }
    };
    usernameColumn = new TextColumn<IndexedJob>() {

      @Override
      public String getValue(IndexedJob job) {
        return job != null ? job.getUsername() : null;
      }
    };

    startDateColumn = new Column<IndexedJob, Date>(
      new DateCell(DateTimeFormat.getFormat(RodaConstants.DEFAULT_DATETIME_FORMAT))) {
      @Override
      public Date getValue(IndexedJob job) {
        return job != null ? job.getStartDate() : null;
      }
    };

    durationColumn = new TextColumn<IndexedJob>() {

      @Override
      public String getValue(IndexedJob job) {
        if (job == null) {
          return null;
        }
        Date end = job.getEndDate() != null ? job.getEndDate() : getDate();
        return Humanize.durationInDHMS(job.getStartDate(), end, DHMSFormat.SHORT);
      }
    };

    statusColumn = new Column<IndexedJob, SafeHtml>(new SafeHtmlCell()) {
      @Override
      public SafeHtml getValue(IndexedJob job) {
        return HtmlSnippetUtils.getJobStateHtml(job.getState(), job.getJobStats());
      }
    };

    objectsTotalCountColumn = new TextColumn<IndexedJob>() {

      @Override
      public String getValue(IndexedJob job) {
        String ret = "";
        if (job != null && job.getJobStats().getSourceObjectsCount() > 0) {
          ret = Integer.toString(job.getJobStats().getSourceObjectsCount());
        }
        return ret;
      }
    };

    objectsSuccessCountColumn = new Column<IndexedJob, SafeHtml>(new SafeHtmlCell()) {

      @Override
      public SafeHtml getValue(IndexedJob job) {
        SafeHtmlBuilder b = new SafeHtmlBuilder();
        if (job != null) {
          b.append(
            job.getJobStats().getSourceObjectsProcessedWithSuccess() > 0 ? SafeHtmlUtils.fromSafeConstant("<span>")
              : SafeHtmlUtils.fromSafeConstant("<span class='ingest-process-counter-0'>"));
          b.append(job.getJobStats().getSourceObjectsProcessedWithSuccess());
          b.append(SafeHtmlUtils.fromSafeConstant("</span>"));
        }
        return b.toSafeHtml();
      }
    };

    objectsPartialSuccessCountColumn = new Column<IndexedJob, SafeHtml>(new SafeHtmlCell()) {

      @Override
      public SafeHtml getValue(IndexedJob job) {
        SafeHtmlBuilder b = new SafeHtmlBuilder();
        if (job != null) {
          b.append(job.getJobStats().getSourceObjectsProcessedWithPartialSuccess() > 0
            ? SafeHtmlUtils.fromSafeConstant("<span>")
            : SafeHtmlUtils.fromSafeConstant("<span class='ingest-process-counter-0'>"));
          b.append(job.getJobStats().getSourceObjectsProcessedWithPartialSuccess());
          b.append(SafeHtmlUtils.fromSafeConstant("</span>"));
        }
        return b.toSafeHtml();
      }
    };

    objectsFailureCountColumn = new Column<IndexedJob, SafeHtml>(new SafeHtmlCell()) {
      @Override
      public SafeHtml getValue(IndexedJob job) {
        SafeHtmlBuilder b = new SafeHtmlBuilder();
        if (job != null) {
          b.append(SafeHtmlUtils.fromSafeConstant("<span"));
          if (job.getJobStats().getSourceObjectsProcessedWithFailure() > 0) {
            b.append(SafeHtmlUtils.fromSafeConstant(" class='ingest-process-failed-column'"));
          } else {
            b.append(SafeHtmlUtils.fromSafeConstant(" class='ingest-process-counter-0'"));
          }
          b.append(SafeHtmlUtils.fromSafeConstant(">"));
          b.append(job.getJobStats().getSourceObjectsProcessedWithFailure());
          b.append(SafeHtmlUtils.fromSafeConstant("</span>"));
        }
        return b.toSafeHtml();
      }
    };

    objectsSkippedCountColumn = new Column<IndexedJob, SafeHtml>(new SafeHtmlCell()) {

      @Override
      public SafeHtml getValue(IndexedJob job) {
        SafeHtmlBuilder b = new SafeHtmlBuilder();
        if (job != null) {
          b.append(
            job.getJobStats().getSourceObjectsProcessedWithSkipped() > 0 ? SafeHtmlUtils.fromSafeConstant("<span>")
              : SafeHtmlUtils.fromSafeConstant("<span class='ingest-process-counter-0'>"));
          b.append(job.getJobStats().getSourceObjectsProcessedWithSkipped());
          b.append(SafeHtmlUtils.fromSafeConstant("</span>"));
        }
        return b.toSafeHtml();
      }
    };

    progressColumn = new TextColumn<IndexedJob>() {
      @Override
      public String getValue(IndexedJob job) {
        return job != null ? job.getJobStats().getCompletionPercentage() + "%" : null;
      }
    };

    nameColumn = withHighlighting(nameColumn,
      Arrays.asList(RodaConstants.JOB_NAME + RodaConstants.INDEX_SEARCH_SUFFIX));
    nameColumn.setSortable(true);
    usernameColumn.setSortable(true);
    startDateColumn.setSortable(true);
    statusColumn.setSortable(true);
    objectsTotalCountColumn.setSortable(true);
    objectsSuccessCountColumn.setSortable(true);
    objectsPartialSuccessCountColumn.setSortable(true);
    objectsFailureCountColumn.setSortable(true);
    objectsSkippedCountColumn.setSortable(true);
    progressColumn.setSortable(true);

    addColumn(nameColumn, messages.jobName(), true, false, 100, Style.Unit.PCT);
    addColumn(usernameColumn, messages.jobCreator(), true, false, 6);
    addColumn(startDateColumn, messages.jobStartDate(), true, false, 11);
    addColumn(durationColumn, messages.jobDuration(), true, true, 6);
    addColumn(statusColumn, messages.jobStatus(), true, false, 7);
    addColumn(progressColumn, messages.jobProgress(), true, true, 6);
    addColumn(objectsTotalCountColumn, messages.jobTotalCountMessage(), true, true, 5);
    addColumn(objectsSuccessCountColumn,
      HtmlSnippetUtils.getIngestProcessJobListIcon("fas fa-check", messages.jobSuccessCountMessage()), true, true, 5);
    addColumn(objectsPartialSuccessCountColumn, HtmlSnippetUtils.getIngestProcessJobListIcon("fas fa-check",
      "fas fa-circle-notch", messages.jobPartialSuccessCountMessage()), true, true, 5);
    addColumn(objectsFailureCountColumn,
      HtmlSnippetUtils.getIngestProcessJobListIcon("fas fa-times", messages.jobFailureCountMessage()), true, true, 5);
    addColumn(objectsSkippedCountColumn,
      HtmlSnippetUtils.getIngestProcessJobListIcon("fas fa-forward", messages.jobSkippedCountMessage()), true, true, 5);

    // default sorting
    display.getColumnSortList().push(new ColumnSortInfo(startDateColumn, false));

  }

  @Override
  protected Sorter getSorter(ColumnSortList columnSortList) {
    Map<Column<IndexedJob, ?>, List<String>> columnSortingKeyMap = new HashMap<>();
    columnSortingKeyMap.put(nameColumn, Collections.singletonList(RodaConstants.JOB_NAME));
    columnSortingKeyMap.put(startDateColumn, Collections.singletonList(RodaConstants.JOB_START_DATE));
    columnSortingKeyMap.put(statusColumn, Collections.singletonList(RodaConstants.JOB_STATE));
    columnSortingKeyMap.put(progressColumn, Collections.singletonList(RodaConstants.JOB_COMPLETION_PERCENTAGE));
    columnSortingKeyMap.put(objectsTotalCountColumn, Collections.singletonList(RodaConstants.JOB_SOURCE_OBJECTS_COUNT));
    columnSortingKeyMap.put(objectsSuccessCountColumn,
      Collections.singletonList(RodaConstants.JOB_SOURCE_OBJECTS_PROCESSED_WITH_SUCCESS));
    columnSortingKeyMap.put(objectsPartialSuccessCountColumn,
      Collections.singletonList(RodaConstants.JOB_SOURCE_OBJECTS_PROCESSED_WITH_PARTIAL_SUCCESS));
    columnSortingKeyMap.put(objectsFailureCountColumn,
      Collections.singletonList(RodaConstants.JOB_SOURCE_OBJECTS_PROCESSED_WITH_FAILURE));
    columnSortingKeyMap.put(objectsSkippedCountColumn,
      Collections.singletonList(RodaConstants.JOB_SOURCE_OBJECTS_PROCESSED_WITH_SKIPPED));
    columnSortingKeyMap.put(usernameColumn, Collections.singletonList(RodaConstants.JOB_USERNAME));
    return createSorter(columnSortList, columnSortingKeyMap);
  }

}
