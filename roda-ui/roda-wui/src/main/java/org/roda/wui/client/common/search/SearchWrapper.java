/**
 * The contents of this file are subject to the license and copyright
 * detailed in the LICENSE file at the root of the source
 * tree and available online at
 *
 * https://github.com/keeps/roda
 */
package org.roda.wui.client.common.search;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

import org.roda.core.data.common.RodaConstants;
import org.roda.core.data.v2.index.IsIndexed;
import org.roda.core.data.v2.index.filter.Filter;
import org.roda.core.data.v2.index.select.SelectedItems;
import org.roda.core.data.v2.index.select.SelectedItemsNone;
import org.roda.wui.client.common.lists.pagination.ListSelectionState;
import org.roda.wui.client.common.lists.utils.AsyncTableCell;
import org.roda.wui.client.common.lists.utils.ListBuilder;
import org.roda.wui.common.client.tools.ConfigurationManager;

import com.google.gwt.core.client.GWT;
import com.google.gwt.user.client.ui.Composite;
import com.google.gwt.user.client.ui.FlowPanel;
import com.google.gwt.user.client.ui.ScrollPanel;

import config.i18n.client.ClientMessages;

/**
 * @author Bruno Ferreira <bferreira@keep.pt>
 */
public class SearchWrapper extends Composite {
  private static final ClientMessages messages = GWT.create(ClientMessages.class);

  private final boolean hasMultipleSearchPanels;
  private final String preselectedDropdownValue;

  private final FlowPanel rootPanel;
  private final FlowPanel mainPanel;
  private final FlowPanel sidePanel;

  // this being not null means that lists should be created inside a ScrollPanel
  // and that the ScrollPanel should be using the specified CSS classes
  private String scrollPanelCssClasses = null;

  private Dropdown searchPanelSelectionDropdown;
  private String listClassForSingleSearchPanel;

  private final Components components;

  public SearchWrapper(boolean hasMultipleSearchPanels, String preselectedDropdownValue) {
    this.searchPanelSelectionDropdown = null;
    this.listClassForSingleSearchPanel = null;
    this.hasMultipleSearchPanels = hasMultipleSearchPanels;
    this.preselectedDropdownValue = preselectedDropdownValue;
    this.components = new Components();

    rootPanel = new FlowPanel();
    rootPanel.setStyleName("searchWrapper");
    mainPanel = new FlowPanel();
    mainPanel.setStyleName("searchWrapperMainPanel");
    sidePanel = new FlowPanel();
    sidePanel.setStyleName("searchWrapperSidePanel");
    rootPanel.add(mainPanel);
    rootPanel.add(sidePanel);
    initWidget(rootPanel);
  }

  public SearchWrapper withListsInsideScrollPanel(String scrollPanelCssClasses) {
    this.scrollPanelCssClasses = scrollPanelCssClasses != null ? scrollPanelCssClasses : "";
    return this;
  }

  public SearchWrapper(boolean hasMultipleSearchPanels) {
    this(hasMultipleSearchPanels, null);
  }

  public <T extends IsIndexed> SearchWrapper createListAndSearchPanel(ListBuilder<T> listBuilder) {
    return createListAndSearchPanel(listBuilder, false, false);
  }

  public <T extends IsIndexed> SearchWrapper createListAndSearchPanel(ListBuilder<T> listBuilder,
                                                                      boolean showSaveButton, boolean hideListAfterClear) {
    return createListAndSearchPanel(listBuilder, showSaveButton, hideListAfterClear, "roda6Card");
  }

  public <T extends IsIndexed> SearchWrapper createListAndSearchPanel(ListBuilder<T> listBuilder,
    boolean showSaveButton, boolean hideListAfterClear, String listClassForMainPanel) {
    mainPanel.addStyleName(listClassForMainPanel);
    AsyncTableCell<T> list = listBuilder.build();

    String defaultLabelText = ConfigurationManager.resolveTranslation(RodaConstants.UI_LISTS_PROPERTY, list.getListId(),
      RodaConstants.UI_LISTS_SEARCH_SELECTEDINFO_LABEL_DEFAULT_I18N_PROPERTY);
    if (defaultLabelText == null) {
      defaultLabelText = messages.searchButton() + " "
        + messages.searchDropdownLabels(list.getClassToReturn().getName());
    }

    SearchPanel<T> searchPanel = createSearchPanel(listBuilder, list, showSaveButton, hideListAfterClear);
    components.put(list.getClassToReturn(), searchPanel, list);
    addToDropdownAndAttach(defaultLabelText, list.getClassToReturn().getSimpleName(), null);

    return this;
  }

  /**
   * Creates a list and search panel for a virtual catalogue: a named search
   * context, defined in configuration under {@code ui.lists.<listId>}, that
   * searches nested (child) documents. Unlike
   * {@link #createListAndSearchPanel(ListBuilder, boolean, boolean, String)},
   * the components are identified by the list id instead of the class of the
   * list objects, so several virtual catalogues can share the same class (e.g.
   * IndexedAIP) without overwriting each other or the regular list of that
   * class.
   *
   * @param listBuilder
   *          builder of the virtual catalogue list, its list id is used as the
   *          dropdown value.
   * @param showSaveButton
   *          whether the save search button should be shown.
   * @param hideListAfterClear
   *          whether the list should be hidden after clearing the search.
   * @return this
   */
  public <T extends IsIndexed> SearchWrapper createVirtualListAndSearchPanel(ListBuilder<T> listBuilder,
    boolean showSaveButton, boolean hideListAfterClear) {
    mainPanel.addStyleName("roda6Card");
    AsyncTableCell<T> list = listBuilder.build();
    String listId = list.getListId();

    String label = ConfigurationManager.resolveTranslation(RodaConstants.UI_LISTS_PROPERTY, listId,
      RodaConstants.UI_LISTS_CATALOGUE_LABEL_I18N_PROPERTY);
    if (label == null) {
      label = listId;
    }
    String icon = getVirtualCatalogueIcon(listId);

    SearchPanel<T> searchPanel = createSearchPanel(listBuilder, list, showSaveButton, hideListAfterClear);
    components.putVirtual(listId, searchPanel, list);
    addToDropdownAndAttach(label, listId, icon);

    return this;
  }

  private <T extends IsIndexed> SearchPanel<T> createSearchPanel(ListBuilder<T> listBuilder, AsyncTableCell<T> list,
    boolean showSaveButton, boolean hideListAfterClear) {
    Filter filter = list.getFilter();
    String allFilter = SearchFilters.searchField();
    boolean incremental = SearchFilters.shouldBeIncremental(filter);

    boolean searchEnabled = ConfigurationManager.getBoolean(true, RodaConstants.UI_LISTS_PROPERTY, list.getListId(),
      RodaConstants.UI_LISTS_SEARCH_ENABLED_PROPERTY);

    SearchPanel<T> searchPanel = new SearchPanel<>(list, filter, allFilter, incremental,
      listBuilder.getOptions().getSearchPlaceholder(), hasMultipleSearchPanels, showSaveButton, hideListAfterClear);
    searchPanel.setVisible(searchEnabled);
    return searchPanel;
  }

  /**
   * The configured icon may be a single Font Awesome icon class (e.g.
   * {@code fa-envelope}), which only renders with a base class, so {@code fa} is
   * added when no other class is given.
   */
  private static String getVirtualCatalogueIcon(String listId) {
    String icon = ConfigurationManager.getString(RodaConstants.UI_LISTS_PROPERTY, listId,
      RodaConstants.UI_LISTS_CATALOGUE_ICON_PROPERTY);
    if (icon != null && icon.trim().startsWith("fa-") && !icon.trim().contains(" ")) {
      icon = "fa " + icon.trim();
    }
    return icon;
  }

  private void addToDropdownAndAttach(String label, String dropdownValue, String icon) {
    initSearchPanelSelectionDropdown();
    searchPanelSelectionDropdown.addItem(label, dropdownValue, icon);
    if (!hasMultipleSearchPanels) {
      listClassForSingleSearchPanel = dropdownValue;
    }

    // add search panel if none has been added yet, note that if there is a
    // preselectedDropdownValue then only the corresponding search panel should be
    // used as the default search panel
    if (mainPanel.getWidgetCount() == 0) {
      if (preselectedDropdownValue != null) {
        if (preselectedDropdownValue.equals(dropdownValue)) {
          attachComponents(dropdownValue);
        }
      } else {
        attachComponents(dropdownValue);
      }
    }
  }

  public SelectedItems<? extends IsIndexed> getSelectedItemsInCurrentList() {
    String lookupClassSimpleName = searchPanelSelectionDropdown != null
      ? searchPanelSelectionDropdown.getSelectedValue()
      : listClassForSingleSearchPanel;
    AsyncTableCell<IsIndexed> list = components.getList(lookupClassSimpleName);
    return list != null ? list.getSelected() : new SelectedItemsNone<>();
  }

  public <T extends IsIndexed> SelectedItems<T> getSelectedItems(Class<T> objectClass) {
    AsyncTableCell<T> list = components.getList(objectClass);
    return list != null ? list.getSelected() : new SelectedItemsNone<>();
  }

  public <T extends IsIndexed> ListSelectionState<T> getListSelectionState(Class<T> objectClass) {
    AsyncTableCell<T> list = components.getList(objectClass);
    return list != null ? list.getListSelectionState() : null;
  }

  public boolean changeDropdownSelectedValue(String objectClassSimpleName) {
    return searchPanelSelectionDropdown.setSelectedValue(objectClassSimpleName, true);
  }

  public void refreshAllLists() {
    components.forEachList(list -> list.refresh());
  }

  public void refreshCurrentList() {
    if (hasMultipleSearchPanels) {
      refreshList(searchPanelSelectionDropdown.getSelectedValue());
    } else {
      refreshAllLists();
    }
  }

  private <T extends IsIndexed> void refreshList(String objectClassSimpleName) {
    AsyncTableCell<T> list = components.getList(objectClassSimpleName);
    if (list != null) {
      list.refresh();
    }
  }

  public <T extends IsIndexed> void setFilter(String objectClassSimpleName, Filter filter) {
    SearchPanel<T> searchPanel = components.getSearchPanel(objectClassSimpleName);
    if (searchPanel != null) {
      searchPanel.setDefaultFilter(filter, SearchFilters.shouldBeIncremental(filter));
    }
  }

  public <T extends IsIndexed> void setFilter(Class<T> objectClass, Filter filter) {
    SearchPanel<T> searchPanel = components.getSearchPanel(objectClass);
    if (searchPanel != null) {
      searchPanel.setDefaultFilter(filter, SearchFilters.shouldBeIncremental(filter));
    }
  }

  public <T extends IsIndexed> void resetToDefaultFilter(Class<T> objectClass) {
    SearchPanel<T> searchPanel = components.getSearchPanel(objectClass);
    if (searchPanel != null) {
      searchPanel.setDefaultFilter(SearchFilters.allFilter(), false);
    }
  }

  private void initSearchPanelSelectionDropdown() {
    if (searchPanelSelectionDropdown == null) {
      searchPanelSelectionDropdown = new Dropdown(true);
      searchPanelSelectionDropdown.addStyleName("searchInputListBox");
      searchPanelSelectionDropdown.addPopupStyleName("searchInputListBoxPopup");
      searchPanelSelectionDropdown.addValueChangeHandler(event -> attachComponents(event.getValue()));
    }
  }

  private <T extends IsIndexed> void attachComponents(String objectClassSimpleName) {
    SearchPanel<T> searchPanel = components.getSearchPanel(objectClassSimpleName);
    AsyncTableCell<T> list = components.getList(objectClassSimpleName);

    mainPanel.clear();
    mainPanel.add(searchPanel);
    sidePanel.clear();
    sidePanel.add(list.getSidePanel());
    if (scrollPanelCssClasses != null) {
      ScrollPanel scrollPanel = new ScrollPanel(list);
      scrollPanel.addStyleName(scrollPanelCssClasses);
      mainPanel.add(scrollPanel);
    } else {
      mainPanel.add(list);
    }

    searchPanelSelectionDropdown.setSelectedValue(objectClassSimpleName, false);
    searchPanel.attachSearchPanelSelectionDropdown(searchPanelSelectionDropdown);
  }

  /**
   * Auxiliary manager for inner components (groups of one searchWrapper and one
   * BasicAsyncTableCell, at least for now) that is used to enforce type coherence
   */
  @SuppressWarnings("unchecked")
  private static class Components {
    private final Map<Class<? extends IsIndexed>, SearchPanel<? extends IsIndexed>> searchPanels = new LinkedHashMap<>();
    private final Map<Class<? extends IsIndexed>, AsyncTableCell<? extends IsIndexed>> lists = new LinkedHashMap<>();
    // virtual catalogues are keyed by list id, as several may share the same class
    private final Map<String, SearchPanel<? extends IsIndexed>> virtualSearchPanels = new LinkedHashMap<>();
    private final Map<String, AsyncTableCell<? extends IsIndexed>> virtualLists = new LinkedHashMap<>();

    /**
     * Add a new set of components associated with a class.
     *
     * @param objectClass
     *          the classe to associate the components with
     * @param searchPanel
     *          the searchWrapper component
     * @param list
     *          the BasicAsyncTableCell component
     * @param <T>
     *          extends IsIndexed, type parameter shared by this set of components
     */
    public <T extends IsIndexed> void put(Class<T> objectClass, SearchPanel<T> searchPanel, AsyncTableCell<T> list) {
      searchPanels.put(objectClass, searchPanel);
      lists.put(objectClass, list);
    }

    /**
     * Add a new set of components associated with a virtual catalogue.
     *
     * @param listId
     *          the id of the virtual catalogue list
     * @param searchPanel
     *          the searchWrapper component
     * @param list
     *          the BasicAsyncTableCell component
     * @param <T>
     *          extends IsIndexed, type parameter shared by this set of components
     */
    <T extends IsIndexed> void putVirtual(String listId, SearchPanel<T> searchPanel, AsyncTableCell<T> list) {
      virtualSearchPanels.put(listId, searchPanel);
      virtualLists.put(listId, list);
    }

    <T extends IsIndexed> SearchPanel<T> getSearchPanel(Class<T> objectClass) {
      return (SearchPanel<T>) searchPanels.get(objectClass);
    }

    <T extends IsIndexed> AsyncTableCell<T> getList(Class<T> objectClass) {
      return (AsyncTableCell<T>) lists.get(objectClass);
    }

    /**
     * @param key
     *          a virtual catalogue list id or the simple name of a class
     */
    <T extends IsIndexed> SearchPanel<T> getSearchPanel(String key) {
      if (virtualSearchPanels.containsKey(key)) {
        return (SearchPanel<T>) virtualSearchPanels.get(key);
      }
      return (SearchPanel<T>) searchPanels.get(classForName(key));
    }

    /**
     * @param key
     *          a virtual catalogue list id or the simple name of a class
     */
    <T extends IsIndexed> AsyncTableCell<T> getList(String key) {
      if (virtualLists.containsKey(key)) {
        return (AsyncTableCell<T>) virtualLists.get(key);
      }
      return (AsyncTableCell<T>) lists.get(classForName(key));
    }

    <T extends IsIndexed> void forEachList(Consumer<AsyncTableCell<T>> action) {
      for (AsyncTableCell<? extends IsIndexed> value : lists.values()) {
        AsyncTableCell<T> list = (AsyncTableCell<T>) value;
        action.accept(list);
      }
      for (AsyncTableCell<? extends IsIndexed> value : virtualLists.values()) {
        AsyncTableCell<T> list = (AsyncTableCell<T>) value;
        action.accept(list);
      }
    }

    // auxiliary
    private <T extends IsIndexed> Class<T> classForName(String classSimpleName) {
      for (Class<? extends IsIndexed> associatedClass : searchPanels.keySet()) {
        if (associatedClass.getSimpleName().equals(classSimpleName)) {
          return (Class<T>) associatedClass;
        }
      }
      return null;
    }
  }

  @Override
  protected void onDetach() {
    components.forEachList(AsyncTableCell::pauseAutoUpdate);
    super.onDetach();
  }
}
