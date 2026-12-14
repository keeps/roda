/**
 * The contents of this file are subject to the license and copyright
 * detailed in the LICENSE file at the root of the source
 * tree and available online at
 *
 * https://github.com/keeps/roda
 */
package org.roda.wui.client.management.members.tabs;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.roda.core.data.v2.jobs.PluginInfo;
import org.roda.core.data.v2.jobs.PreservationActionInfo;

import com.google.gwt.core.client.GWT;
import com.google.gwt.user.client.ui.CheckBox;
import com.google.gwt.user.client.ui.Composite;
import com.google.gwt.user.client.ui.FlowPanel;
import com.google.gwt.user.client.ui.HTMLPanel;
import com.google.gwt.user.client.ui.Label;
import com.google.gwt.user.client.ui.ListBox;
import com.google.gwt.user.client.ui.TextBox;

import config.i18n.client.ClientMessages;

/**
 * Lets the user pick preservation actions, with a category filter, a search box
 * and the details of the action being looked at.
 */
public class PreservationActionsSelector extends Composite {
  private static final ClientMessages messages = GWT.create(ClientMessages.class);
  private static final String ALL_CATEGORIES = "all";

  private final List<PreservationActionInfo> actions;
  private final Set<String> selectedAliases = new LinkedHashSet<>();
  private final ListBox categoryBox = new ListBox();
  private final TextBox searchBox = new TextBox();
  private final FlowPanel listColumn = new FlowPanel();
  private final FlowPanel detailsColumn = new FlowPanel();
  private PreservationActionInfo shown;

  public PreservationActionsSelector(List<PreservationActionInfo> actions) {
    this.actions = new ArrayList<>(actions);
    this.actions.sort(Comparator.comparing(a -> a.getPlugin().getName(), String.CASE_INSENSITIVE_ORDER));

    FlowPanel layout = new FlowPanel();
    layout.addStyleName("preservation-actions-selector");
    layout.add(buildFilters());

    FlowPanel split = new FlowPanel();
    split.addStyleName("split-panel-container");
    listColumn.addStyleName("split-panel-column plugin-list-column");
    detailsColumn.addStyleName("split-panel-column right-side");
    split.add(listColumn);
    split.add(detailsColumn);
    layout.add(split);

    initWidget(layout);
    refreshList();
  }

  public List<String> getSelectedAliases() {
    return new ArrayList<>(selectedAliases);
  }

  private FlowPanel buildFilters() {
    FlowPanel filters = new FlowPanel();
    filters.addStyleName("search-filter-container mb-16");

    FlowPanel categoryGroup = new FlowPanel();
    categoryGroup.addStyleName("input-group");
    Label categoryLabel = new Label(messages.createJobCategorySelect());
    categoryLabel.addStyleName("label");
    categoryBox.addStyleName("form-listbox");
    categoryBox.addItem(messages.showPluginCategories("All"), ALL_CATEGORIES);
    Set<String> categories = actions.stream().map(PreservationActionInfo::getPlugin)
      .filter(p -> p.getCategories() != null).flatMap(p -> p.getCategories().stream())
      .collect(Collectors.toCollection(TreeSet::new));
    for (String category : categories) {
      categoryBox.addItem(messages.showPluginCategories(category), category);
    }
    categoryGroup.add(categoryLabel);
    categoryGroup.add(categoryBox);

    FlowPanel searchGroup = new FlowPanel();
    searchGroup.addStyleName("input-group");
    Label searchLabel = new Label(messages.search());
    searchLabel.addStyleName("label");
    searchBox.addStyleName("form-textbox");
    searchGroup.add(searchLabel);
    searchGroup.add(searchBox);

    categoryBox.addChangeHandler(event -> refreshList());
    searchBox.addKeyUpHandler(event -> refreshList());

    filters.add(categoryGroup);
    filters.add(searchGroup);
    return filters;
  }

  private void refreshList() {
    listColumn.clear();
    List<PreservationActionInfo> visible = actions.stream().filter(this::matches)
      .collect(Collectors.toList());

    if (visible.isEmpty()) {
      showDetails(null);
      return;
    }

    for (PreservationActionInfo action : visible) {
      listColumn.add(buildItem(action));
    }

    if (shown == null || !visible.contains(shown)) {
      showDetails(visible.get(0));
    } else {
      showDetails(shown);
    }
  }

  private boolean matches(PreservationActionInfo action) {
    PluginInfo plugin = action.getPlugin();
    String category = categoryBox.getSelectedValue();
    if (category != null && !ALL_CATEGORIES.equals(category)
      && (plugin.getCategories() == null || !plugin.getCategories().contains(category))) {
      return false;
    }
    String search = searchBox.getText();
    if (search == null || search.trim().isEmpty()) {
      return true;
    }
    String text = search.trim().toLowerCase();
    return plugin.getName().toLowerCase().contains(text)
      || (plugin.getDescription() != null && plugin.getDescription().toLowerCase().contains(text));
  }

  private FlowPanel buildItem(PreservationActionInfo action) {
    FlowPanel item = new FlowPanel();
    item.addStyleName("plugin-list-item-new preservation-action-item");
    item.addStyleName(PreservationActionWidgets.categoryStyle(action.getPlugin()));
    if (action.equals(shown)) {
      item.addStyleName("selected-plugin");
    }

    CheckBox checkBox = new CheckBox();
    checkBox.setValue(selectedAliases.contains(action.getAlias()));
    checkBox.addValueChangeHandler(event -> {
      if (Boolean.TRUE.equals(event.getValue())) {
        selectedAliases.add(action.getAlias());
      } else {
        selectedAliases.remove(action.getAlias());
      }
    });

    Label name = new Label(action.getPlugin().getName());
    name.addStyleName("preservation-action-item-name");
    name.addClickHandler(event -> {
      showDetails(action);
      for (int i = 0; i < listColumn.getWidgetCount(); i++) {
        listColumn.getWidget(i).removeStyleName("selected-plugin");
      }
      item.addStyleName("selected-plugin");
    });

    item.add(checkBox);
    item.add(name);
    return item;
  }

  private void showDetails(PreservationActionInfo action) {
    shown = action;
    detailsColumn.clear();

    if (action == null) {
      detailsColumn.add(new Label(messages.noPluginsFoundMatchingYourCriteria()));
      return;
    }

    PluginInfo plugin = action.getPlugin();
    Label title = new Label(plugin.getName());
    title.addStyleName("plugin-header-title mb-8");
    detailsColumn.add(title);

    FlowPanel tags = PreservationActionWidgets.buildTags(plugin);
    tags.addStyleName("mb-16");
    detailsColumn.add(tags);

    HTMLPanel description = new HTMLPanel("p", plugin.getDescription() == null ? "" : plugin.getDescription());
    description.addStyleName("description-text");
    detailsColumn.add(description);
  }
}
