/**
 * The contents of this file are subject to the license and copyright
 * detailed in the LICENSE file at the root of the source
 * tree and available online at
 *
 * https://github.com/keeps/roda
 */
package org.roda.wui.client.common.search;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import org.roda.core.data.common.RodaConstants;
import org.roda.core.data.v2.index.filter.AndFiltersParameters;
import org.roda.core.data.v2.index.filter.FilterParameter;
import org.roda.core.data.v2.index.filter.OrFiltersParameters;
import org.roda.core.data.v2.index.filter.ParentWhichFilterParameter;
import org.roda.core.data.v2.index.filter.SimpleFilterParameter;
import org.roda.wui.common.client.tools.StringUtils;

import com.google.gwt.core.client.GWT;
import com.google.gwt.safehtml.shared.SafeHtmlUtils;
import com.google.gwt.user.client.ui.Button;
import com.google.gwt.user.client.ui.Composite;
import com.google.gwt.user.client.ui.FlowPanel;
import com.google.gwt.user.client.ui.FocusPanel;
import com.google.gwt.user.client.ui.HTML;

import config.i18n.client.ClientMessages;

/**
 * Collapsible block for a {@code nested_group} search field. Like the top-level
 * advanced search, the user picks which of the group's sub-fields to search
 * over, adding and removing rows. The filled rows are compiled into a
 * {@link ParentWhichFilterParameter}, matching parent documents that have a
 * nested child matching them, with rows of the same sub-field combined with OR
 * and different sub-fields with AND.
 *
 * @author Alexandre Flores <aflores@keep.pt>
 */
public class NestedSearchGroupPanel extends Composite {
  private static final ClientMessages messages = GWT.create(ClientMessages.class);
  private static final String COLLAPSED_STYLE = "search-field-nested-group-collapsed";

  private final SearchField nestedGroup;
  private final AdvancedSearchFieldsPanel nestedFieldsPanel;
  private final FlowPanel panel = new FlowPanel();
  private final HTML header = new HTML();
  private final FlowPanel body = new FlowPanel();
  private boolean expanded;

  public NestedSearchGroupPanel(String classSimpleName, SearchField nestedGroup, Consumer<Integer> keydownHandler) {
    this.nestedGroup = nestedGroup;

    FocusPanel headerPanel = new FocusPanel(header);
    headerPanel.addClickHandler(event -> setExpanded(!expanded));

    nestedFieldsPanel = new AdvancedSearchFieldsPanel(classSimpleName, nestedGroup, keydownHandler);
    Button addNestedField = new Button(messages.addSearchField());
    addNestedField.addClickHandler(event -> nestedFieldsPanel.addSearchFieldPanel());
    body.add(nestedFieldsPanel);
    body.add(addNestedField);

    panel.add(headerPanel);
    panel.add(body);
    initWidget(panel);

    panel.addStyleName("search-field-nested-group");
    headerPanel.addStyleName("search-field-nested-group-header");
    header.addStyleName("search-field-nested-group-header-content");
    body.addStyleName("search-field-nested-group-body");
    addNestedField.setStyleName("btn btn-plus search-field-nested-group-add");

    setExpanded(true);
  }

  public boolean isExpanded() {
    return expanded;
  }

  public void setExpanded(boolean expanded) {
    this.expanded = expanded;
    body.setVisible(expanded);
    String label = StringUtils.isNotBlank(nestedGroup.getNestedHeaderLabel()) ? nestedGroup.getNestedHeaderLabel()
      : nestedGroup.getId();
    header.setHTML("<span>" + SafeHtmlUtils.htmlEscape(label) + "</span><i class=\"fa "
      + (expanded ? "fa-chevron-down" : "fa-chevron-right") + "\"></i>");
    if (expanded) {
      panel.removeStyleName(COLLAPSED_STYLE);
    } else {
      panel.addStyleName(COLLAPSED_STYLE);
    }
  }

  /**
   * Combines the filled rows like the top-level advanced search does: rows of the
   * same sub-field with OR, and the different sub-fields with AND.
   *
   * @return a {@link ParentWhichFilterParameter} matching the parent documents
   *         that have a nested child matching the combined rows, or {@code null}
   *         if none of the rows is filled.
   */
  public FilterParameter getFilter() {
    // filled rows grouped by sub-field, in the order the sub-fields first appear
    Map<String, List<FilterParameter>> filtersByField = new LinkedHashMap<>();
    for (int i = 0; i < nestedFieldsPanel.getWidgetCount(); i++) {
      if (!(nestedFieldsPanel.getWidget(i) instanceof SearchFieldPanel)) {
        continue;
      }
      SearchFieldPanel nestedFieldPanel = (SearchFieldPanel) nestedFieldsPanel.getWidget(i);
      FilterParameter filterParameter = nestedFieldPanel.getFilter();

      if (filterParameter instanceof SimpleFilterParameter
        && RodaConstants.SEARCH_FIELD_TYPE_CONTROLLED.equals(nestedFieldPanel.getSearchField().getType())
        && RodaConstants.NONE_SELECTED_LEVEL.equals(((SimpleFilterParameter) filterParameter).getValue())) {
        filterParameter = null;
      }

      if (filterParameter != null) {
        filtersByField.computeIfAbsent(nestedFieldPanel.getSearchField().getId(), id -> new ArrayList<>())
          .add(filterParameter);
      }
    }

    if (filtersByField.isEmpty()) {
      return null;
    }

    // rows of the same sub-field are combined with OR, and the sub-fields with AND
    List<FilterParameter> childFilters = new ArrayList<>();
    for (List<FilterParameter> fieldFilters : filtersByField.values()) {
      childFilters.add(fieldFilters.size() == 1 ? fieldFilters.get(0) : new OrFiltersParameters(fieldFilters));
    }

    return new ParentWhichFilterParameter(nestedGroup.getNestedParentFilter(), new AndFiltersParameters(childFilters));
  }
}
