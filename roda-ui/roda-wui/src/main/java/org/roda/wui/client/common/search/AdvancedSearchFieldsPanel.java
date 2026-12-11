/**
 * The contents of this file are subject to the license and copyright
 * detailed in the LICENSE file at the root of the source
 * tree and available online at
 *
 * https://github.com/keeps/roda
 */
package org.roda.wui.client.common.search;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.MissingResourceException;
import java.util.function.Consumer;

import org.roda.core.data.common.RodaConstants;
import org.roda.core.data.exceptions.GenericException;
import org.roda.core.data.v2.index.filter.SimpleFilterParameter;
import org.roda.core.data.v2.ip.IndexedAIP;
import org.roda.core.data.v2.ip.IndexedFile;
import org.roda.core.data.v2.ip.IndexedRepresentation;
import org.roda.wui.client.common.utils.ListboxUtils;
import org.roda.wui.client.common.utils.Tree;
import org.roda.wui.common.client.ClientLogger;
import org.roda.wui.common.client.tools.ConfigurationManager;
import org.roda.wui.common.client.tools.StringUtils;
import com.google.gwt.event.dom.client.ClickHandler;
import com.google.gwt.event.logical.shared.HasValueChangeHandlers;
import com.google.gwt.event.logical.shared.ValueChangeEvent;
import com.google.gwt.event.logical.shared.ValueChangeHandler;
import com.google.gwt.event.shared.HandlerRegistration;
import com.google.gwt.user.client.ui.FlowPanel;
import com.google.gwt.user.client.ui.ListBox;
import com.google.gwt.user.client.ui.Widget;

public class AdvancedSearchFieldsPanel extends FlowPanel implements HasValueChangeHandlers<Integer> {
  private static final ClientLogger LOGGER = new ClientLogger(AdvancedSearchFieldsPanel.class.getName());

  private final String classSimpleName;
  private final boolean nested;
  private final Consumer<Integer> fieldkeydownHandler;
  private final Map<String, SearchField> searchFields = new HashMap<>();
  private ListBox searchAdvancedFieldOptions;

  /**
   * Creates a panel with the advanced search fields configured for a class.
   *
   * @param classSimpleName
   *          the simple name of the indexed class being searched.
   * @param parentField
   *          the nested group this panel belongs to, or {@code null} for the
   *          top-level panel. In a nested panel the selectable fields are the
   *          group's sub-fields, and search suggestions are disabled (not yet
   *          supported for nested fields).
   * @param keydownHandler
   *          handler for key presses in the field inputs.
   */
  public AdvancedSearchFieldsPanel(String classSimpleName, SearchField parentField, Consumer<Integer> keydownHandler) {
    this(classSimpleName, getSearchFieldsFromConfig(classSimpleName, parentField), keydownHandler, parentField != null);
  }

  /**
   * Sets up the panel with the given fields: lists them in the field selector, in
   * alphabetical order of their labels, and adds a row for each fixed field.
   *
   * @param classSimpleName
   *          the simple name of the indexed class being searched.
   * @param searchFieldsList
   *          the fields that can be selected in this panel.
   * @param keydownHandler
   *          handler for key presses in the field inputs.
   * @param nested
   *          whether this panel holds the sub-fields of a nested group.
   */
  private AdvancedSearchFieldsPanel(String classSimpleName, List<SearchField> searchFieldsList,
    Consumer<Integer> keydownHandler, boolean nested) {
    super();

    this.nested = nested;
    this.classSimpleName = classSimpleName;
    fieldkeydownHandler = keydownHandler;

    searchAdvancedFieldOptions = new ListBox();

    addStyleName("searchAdvancedFieldsPanel empty");

    for (SearchField searchField : searchFieldsList) {
      String id = searchField.getId();
      String label = StringUtils.isNotBlank(searchField.getLabel()) ? searchField.getLabel() : id;
      ListboxUtils.insertItemByAlphabeticOrder(searchAdvancedFieldOptions, label, id);
      searchFields.put(id, searchField);
    }

    for (SearchField searchField : searchFieldsList) {
      if (searchField.isFixed()) {
        addSearchFieldPanel(searchField.getId());
      }
    }
  }

  /**
   * Reads the search fields configured for a class: its top-level fields, or the
   * sub-fields of {@code parentField} if it is not {@code null}. Fields with an
   * invalid configuration are logged and skipped.
   */
  private static List<SearchField> getSearchFieldsFromConfig(String classSimpleName, SearchField parentField) {
    String prefix = RodaConstants.SEARCH_FIELD_PREFIX + '.' + classSimpleName;
    List<String> fields;
    if (parentField == null) {
      fields = ConfigurationManager.getStringList(prefix);
    } else {
      prefix = prefix + '.' + parentField.getId();
      fields = ConfigurationManager.getStringList(prefix, RodaConstants.SEARCH_FIELD_NESTED_FIELDS);
    }

    List<SearchField> searchFields = new ArrayList<>();
    for (String field : fields) {
      String fieldPrefix = prefix + '.' + field;
      try {
        searchFields.add(getSearchFieldFromConfig(field, fieldPrefix, parentField != null));
      } catch (GenericException e) {
        LOGGER.warn("Skipping advanced search field '" + fieldPrefix + "': " + e.getMessage());
      }
    }

    return searchFields;
  }

  /**
   * Parses a search field whose properties are defined under the given
   * configuration prefix. Delegates to different methods depending on whether the
   * field is a nested group or not.
   *
   * @param nested
   *          whether the field is a sub-field of a nested group
   * @return the parsed search field.
   * @throws GenericException
   *           if the configuration of the field is incomplete or invalid.
   */
  private static SearchField getSearchFieldFromConfig(String field, String fieldPrefix, boolean nested)
    throws GenericException {
    String fieldType = ConfigurationManager.getString(fieldPrefix, RodaConstants.SEARCH_FIELD_TYPE);
    String fieldLabelI18N = ConfigurationManager.getString(fieldPrefix, RodaConstants.SEARCH_FIELD_I18N);
    boolean fieldFixed = ConfigurationManager.getBoolean(false, fieldPrefix, RodaConstants.SEARCH_FIELD_FIXED);

    if (RodaConstants.SEARCH_FIELD_TYPE_NESTED_GROUP.equals(fieldType)) {
      if (nested) {
        throw new GenericException("nested search groups cannot contain other nested groups");
      }
      return getNestedGroupFromConfig(field, fieldPrefix, fieldLabelI18N, fieldFixed);
    } else {
      return getNormalFieldFromConfig(field, fieldPrefix, fieldType, fieldLabelI18N, fieldFixed);
    }
  }

  /**
   * Parses a regular (non nested group) search field.
   *
   * @param field
   *          the field identifier.
   * @param fieldPrefix
   *          the configuration prefix under which the field's properties are
   *          defined.
   * @param fieldType
   *          the configured field type.
   * @param fieldLabelI18N
   *          the configured i18n key of the field label.
   * @param fieldFixed
   *          whether the field is shown by default.
   * @return the parsed search field.
   * @throws GenericException
   *           if the field's {@code fields}, {@code type} or {@code i18n}
   *           property is missing.
   */
  private static SearchField getNormalFieldFromConfig(String field, String fieldPrefix, String fieldType,
    String fieldLabelI18N, boolean fieldFixed) throws GenericException {
    String fieldsNames = ConfigurationManager.getString(fieldPrefix, RodaConstants.SEARCH_FIELD_FIELDS);
    if (fieldsNames == null || fieldType == null || fieldLabelI18N == null) {
      throw new GenericException("incomplete configuration for search field '" + fieldPrefix + "'");
    }

    String fieldI18NPrefix = ConfigurationManager.getString(fieldPrefix, RodaConstants.SEARCH_FIELD_I18N_PREFIX);
    List<String> fieldsValues = ConfigurationManager.getStringList(fieldPrefix, RodaConstants.SEARCH_FIELD_VALUES);
    String suggestField = ConfigurationManager.getString(fieldPrefix, RodaConstants.SEARCH_FIELD_TYPE_SUGGEST_FIELD);
    boolean suggestPartial = ConfigurationManager.getBoolean(false, fieldPrefix,
        RodaConstants.SEARCH_FIELD_TYPE_SUGGEST_PARTIAL);

    SearchField searchField = new SearchField();
    List<String> fieldsNamesList = Arrays.asList(fieldsNames.split(","));

    searchField.setId(field);
    searchField.setSearchFields(fieldsNamesList);
    searchField.setType(fieldType);
    try {
      searchField.setLabel(ConfigurationManager.getTranslation(fieldLabelI18N));
    } catch (MissingResourceException e) {
      searchField.setLabel(fieldLabelI18N);
    }
    searchField.setFixed(fieldFixed);

    if (fieldsValues != null) {

      Map<String, String> labels = new HashMap<>();
      for (String fieldValue : fieldsValues) {
        labels.put(fieldValue, ConfigurationManager.getTranslation(fieldI18NPrefix, fieldValue));
      }

      Tree<String> terms = new Tree<>(field, field);
      for (String value : fieldsValues) {
        terms.addChild(labels.get(value), value);
      }
      searchField.setTerms(terms);
    }

    if (suggestField != null) {
      searchField.setSuggestField(suggestField);
    }

    searchField.setSuggestPartial(suggestPartial);

    return searchField;
  }

  /**
   * Parses a {@code nested_group} search field. Its sub-fields are not parsed
   * here: the nested panel of the group reads them when it is created.
   *
   * @param field
   *          the group identifier.
   * @param fieldPrefix
   *          the configuration prefix under which the group's properties are
   *          defined.
   * @param fieldLabelI18N
   *          the configured i18n key of the group label.
   * @param fieldFixed
   *          whether the group is shown by default.
   * @return the parsed nested group, whose parent filter matches the parent
   *         documents by their {@code content_type}.
   * @throws GenericException
   *           if the group's {@code nested_parent_content_type}, {@code i18n} or
   *           {@code nested_header_i18n} property is missing, or if it lists no
   *           sub-fields.
   */
  private static SearchField getNestedGroupFromConfig(String field, String fieldPrefix, String fieldLabelI18N,
    boolean fieldFixed) throws GenericException {
    String parentContentType = ConfigurationManager.getString(fieldPrefix,
      RodaConstants.SEARCH_FIELD_NESTED_PARENT_CONTENT_TYPE);
    String headerI18N = ConfigurationManager.getString(fieldPrefix, RodaConstants.SEARCH_FIELD_NESTED_HEADER_I18N);
    if (StringUtils.isBlank(parentContentType) || fieldLabelI18N == null || headerI18N == null) {
      throw new GenericException("incomplete configuration for nested search group '" + fieldPrefix + "'");
    }

    if (ConfigurationManager.getStringList(fieldPrefix, RodaConstants.SEARCH_FIELD_NESTED_FIELDS).isEmpty()) {
      throw new GenericException(
        "property '" + fieldPrefix + '.' + RodaConstants.SEARCH_FIELD_NESTED_FIELDS + "' lists no sub-fields");
    }

    SearchField searchField = new SearchField();
    searchField.setId(field);
    searchField.setSearchFields(new ArrayList<>());
    searchField.setType(RodaConstants.SEARCH_FIELD_TYPE_NESTED_GROUP);
    try {
      searchField.setLabel(ConfigurationManager.getTranslation(fieldLabelI18N));
    } catch (MissingResourceException e) {
      searchField.setLabel(fieldLabelI18N);
    }
    try {
      searchField.setNestedHeaderLabel(ConfigurationManager.getTranslation(headerI18N));
    } catch (MissingResourceException e) {
      searchField.setNestedHeaderLabel(headerI18N);
    }
    searchField.setFixed(fieldFixed);
    searchField.setNestedGroup(true);
    searchField
      .setNestedParentFilter(new SimpleFilterParameter(RodaConstants.INDEX_CONTENT_TYPE, parentContentType.trim()));
    return searchField;
  }

  public void addSearchFieldPanel() {
    addSearchFieldPanel(null);
  }

  /**
   * Adds a row for the given field. Does nothing if no field is given and the
   * panel has no valid fields to fall back to.
   *
   * @param field
   *          the identifier of the field to select in the new row, or
   *          {@code null} to select the first field in the selector.
   */
  public void addSearchFieldPanel(String field) {
    final SearchFieldPanel searchFieldPanel = new SearchFieldPanel(classSimpleName, fieldkeydownHandler);
    String selectedField = field;

    searchFieldPanel.setSearchAdvancedFields(searchAdvancedFieldOptions);
    searchFieldPanel.setSearchFields(searchFields);

    if (selectedField == null) {
      selectedField = searchFieldPanel.getFirstSearchField();
      if (selectedField == null) {
        // no valid field configured
        return;
      }
    }

    searchFieldPanel.selectSearchField(selectedField);

    ClickHandler clickHandler = event -> {
      AdvancedSearchFieldsPanel.this.remove(searchFieldPanel);
      if (AdvancedSearchFieldsPanel.this.getWidgetCount() == 0) {
        AdvancedSearchFieldsPanel.this.addStyleName("empty");
        AdvancedSearchFieldsPanel.this.onChange();
        addWarningToDuplicateFields();
      }
    };

    searchFieldPanel.addRemoveClickHandler(clickHandler);
    searchFieldPanel.addValueChangeHandler(event -> setSuggestions(searchFieldPanel));

    searchFieldPanel.addListBoxChangeHandler(event -> addWarningToDuplicateFields());

    setSuggestions(searchFieldPanel);
    add(searchFieldPanel);
    removeStyleName("empty");

    onChange();
    addWarningToDuplicateFields();
  }

  /**
   * Shows a warning on every row whose field is already selected in a previous
   * row, labelled with the field's translated label, and hides it on the others.
   */
  private void addWarningToDuplicateFields() {
    List<String> activeFields = new ArrayList<>();
    for (int i = 0; i < getWidgetCount(); i++) {
      Widget widget = getWidget(i);

      if (widget instanceof SearchFieldPanel) {
        SearchFieldPanel fieldPanel = (SearchFieldPanel) widget;
        ListBox listBox = fieldPanel.getAdvancedFieldBox();

        if (activeFields.contains(listBox.getSelectedValue())) {
          SearchField selectedField = searchFields.get(listBox.getSelectedValue());
          String itemLabel = selectedField != null && StringUtils.isNotBlank(selectedField.getLabel())
            ? selectedField.getLabel()
            : listBox.getSelectedValue();
          fieldPanel.setWarningVisible(true, itemLabel);
        } else {
          activeFields.add(listBox.getSelectedValue());
          fieldPanel.setWarningVisible(false);
        }
      }
    }
  }

  /**
   * Adds a suggestion box to the row if its field is of type {@code suggest}.
   * Suggestions are not yet supported for the sub-fields of a nested group, so
   * nothing is added in a nested panel.
   *
   * @param searchFieldPanel
   *          the row to add the suggestion box to.
   */
  private void setSuggestions(SearchFieldPanel searchFieldPanel) {
    SearchField searchField = searchFieldPanel.getSearchField();

    if (!nested && searchField.getType().equals(RodaConstants.SEARCH_FIELD_TYPE_SUGGEST)) {
      if (classSimpleName.equals(IndexedAIP.class.getSimpleName())) {
        searchFieldPanel.addInputSearchSuggestBox(
          new SearchSuggestBox<>(IndexedAIP.class, searchField.getSuggestField(), searchField.isSuggestPartial()));
      } else if (classSimpleName.equals(IndexedRepresentation.class.getSimpleName())) {
        searchFieldPanel.addInputSearchSuggestBox(new SearchSuggestBox<>(IndexedRepresentation.class,
          searchField.getSuggestField(), searchField.isSuggestPartial()));
      } else if (classSimpleName.equals(IndexedFile.class.getSimpleName())) {
        searchFieldPanel.addInputSearchSuggestBox(
          new SearchSuggestBox<>(IndexedFile.class, searchField.getSuggestField(), searchField.isSuggestPartial()));
      }
    }
  }

  @Override
  public HandlerRegistration addValueChangeHandler(ValueChangeHandler<Integer> handler) {
    return addHandler(handler, ValueChangeEvent.getType());
  }

  protected void onChange() {
    ValueChangeEvent.fire(this, getWidgetCount());
  }

}
