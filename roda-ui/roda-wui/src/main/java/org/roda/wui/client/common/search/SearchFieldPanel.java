/**
 * The contents of this file are subject to the license and copyright
 * detailed in the LICENSE file at the root of the source
 * tree and available online at
 *
 * https://github.com/keeps/roda
 */
package org.roda.wui.client.common.search;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import org.roda.core.data.common.RodaConstants;
import org.roda.core.data.v2.index.filter.BasicSearchFilterParameter;
import org.roda.core.data.v2.index.filter.DateIntervalFilterParameter;
import org.roda.core.data.v2.index.filter.FilterParameter;
import org.roda.core.data.v2.index.filter.LongRangeFilterParameter;
import org.roda.core.data.v2.index.filter.SimpleFilterParameter;
import org.roda.wui.client.common.utils.ListboxUtils;
import org.roda.wui.client.common.utils.Tree;
import org.roda.wui.common.client.ClientLogger;
import org.roda.wui.common.client.tools.Humanize;

import com.google.gwt.core.client.GWT;
import com.google.gwt.event.dom.client.ChangeEvent;
import com.google.gwt.event.dom.client.ChangeHandler;
import com.google.gwt.event.dom.client.ClickHandler;
import com.google.gwt.event.dom.client.KeyDownEvent;
import com.google.gwt.event.dom.client.KeyDownHandler;
import com.google.gwt.event.logical.shared.HasValueChangeHandlers;
import com.google.gwt.event.logical.shared.ValueChangeEvent;
import com.google.gwt.event.logical.shared.ValueChangeHandler;
import com.google.gwt.event.shared.HandlerRegistration;
import com.google.gwt.user.client.ui.Button;
import com.google.gwt.user.client.ui.CheckBox;
import com.google.gwt.user.client.ui.Composite;
import com.google.gwt.user.client.ui.FlowPanel;
import com.google.gwt.user.client.ui.Label;
import com.google.gwt.user.client.ui.ListBox;
import com.google.gwt.user.client.ui.SimplePanel;
import com.google.gwt.user.client.ui.TextBox;

import config.i18n.client.ClientMessages;

public class SearchFieldPanel extends Composite implements HasValueChangeHandlers<String> {
  private static final ClientMessages messages = GWT.create(ClientMessages.class);

  @SuppressWarnings("unused")
  private ClientLogger logger = new ClientLogger(getClass().getName());

  private FlowPanel panel;
  private FlowPanel leftPanel;
  private FlowPanel inputPanel;
  private Button remove = new Button("<i class=\"fa fa-close\"></i>");
  private SimplePanel duplicateWarningPanel;
  private Label duplicateWarningLabel;

  private SearchField searchField;

  // Simple search field
  private Label fieldLabel;
  private ListBox fieldBox;

  // Complex search field
  private ListBox searchAdvancedFields;
  private Map<String, SearchField> searchFields;

  // Text
  private TextBox inputText;
  // Date
  private TextBox inputDateBox;
  // Date interval
  private Label inputDateBoxFromLabel;
  private TextBox inputDateBoxFrom;
  private Label inputDateBoxToLabel;
  private TextBox inputDateBoxTo;
  // Numeric
  private TextBox inputNumeric;
  // Numeric interval
  private Label inputNumericFromLabel;
  private TextBox inputNumericFrom;
  private Label inputNumericToLabel;
  private TextBox inputNumericTo;
  // Storage
  private Label inputStorageSizeFromLabel;
  private TextBox inputStorageSizeFrom;
  private Label inputStorageSizeToLabel;
  private TextBox inputStorageSizeTo;
  private ListBox inputStorageSizeList;
  // Boolean
  private CheckBox inputCheckBox;
  // Suggestion
  private SearchSuggestBox<?> inputSearchSuggestBox = null;
  // controlled
  private ListBox inputControlled;
  // Nested group
  private NestedSearchGroupPanel inputNestedGroup = null;

  private final String classSimpleName;
  private final Consumer<Integer> innerKeydownHandler;

  public SearchFieldPanel(String classSimpleName, Consumer<Integer> innerKeydownHandler) {
    this.classSimpleName = classSimpleName;
    this.innerKeydownHandler = innerKeydownHandler;
    panel = new FlowPanel();
    leftPanel = new FlowPanel();
    inputPanel = new FlowPanel();
    fieldLabel = new Label();
    fieldBox = new ListBox();
    searchAdvancedFields = new ListBox();
    duplicateWarningPanel = new SimplePanel();
    duplicateWarningLabel = new Label();

    KeyDownHandler keyDownHandler = new KeyDownHandler() {
      @Override
      public void onKeyDown(KeyDownEvent event) {
        innerKeydownHandler.accept(event.getNativeKeyCode());
      }
    };

    inputText = new TextBox();
    inputText.addKeyDownHandler(keyDownHandler);

    inputDateBox = createDateTextBox(messages.searchFieldDatePlaceHolder(), keyDownHandler);

    inputDateBoxFromLabel = new Label(messages.genericRangeFieldFrom());
    inputDateBoxFrom = createDateTextBox(messages.searchFieldDateFromPlaceHolder(), keyDownHandler);

    inputDateBoxToLabel = new Label(messages.genericRangeFieldTo());
    inputDateBoxTo = createDateTextBox(messages.searchFieldDateToPlaceHolder(), keyDownHandler);

    inputNumeric = new TextBox();
    // inputNumeric.getElement().setPropertyString("placeholder", messages.searchFieldNumericPlaceHolder());
    inputNumeric.getElement().setAttribute("type", "number");
    inputNumeric.addKeyDownHandler(keyDownHandler);
    inputNumericFromLabel = new Label(messages.genericRangeFieldFrom());
    inputNumericFrom = new TextBox();
    // inputNumericFrom.getElement().setPropertyString("placeholder", messages.searchFieldNumericFromPlaceHolder());
    inputNumericFrom.getElement().setAttribute("type", "number");
    inputNumericFrom.addKeyDownHandler(keyDownHandler);
    inputNumericToLabel = new Label(messages.genericRangeFieldTo());
    inputNumericTo = new TextBox();
    // inputNumericTo.getElement().setPropertyString("placeholder", messages.searchFieldNumericToPlaceHolder());
    inputNumericTo.getElement().setAttribute("type", "number");
    inputNumericTo.addKeyDownHandler(keyDownHandler);

    inputStorageSizeFromLabel = new Label(messages.genericRangeFieldFrom());
    inputStorageSizeFrom = new TextBox();
    // inputStorageSizeFrom.getElement().setPropertyString("placeholder", messages.searchFieldNumericFromPlaceHolder());
    inputStorageSizeFrom.getElement().setAttribute("type", "number");
    inputStorageSizeFrom.addKeyDownHandler(keyDownHandler);
    inputStorageSizeToLabel = new Label(messages.genericRangeFieldTo());
    inputStorageSizeTo = new TextBox();
    // inputStorageSizeTo.getElement().setPropertyString("placeholder", messages.searchFieldNumericToPlaceHolder());
    inputStorageSizeTo.getElement().setAttribute("type", "number");
    inputStorageSizeTo.addKeyDownHandler(keyDownHandler);
    inputStorageSizeList = new ListBox();
    for (String unit : Humanize.UNITS) {
      inputStorageSizeList.addItem(unit, unit);
    }
    inputStorageSizeList.getElement().setAttribute("title", messages.inputStorageSizeList());
    inputStorageSizeList.addKeyDownHandler(keyDownHandler);

    inputCheckBox = new CheckBox();
    inputCheckBox.addKeyDownHandler(keyDownHandler);

    inputControlled = new ListBox();
    inputControlled.addKeyDownHandler(keyDownHandler);

    panel.add(leftPanel);

    initWidget(panel);

    searchAdvancedFields.addChangeHandler(new ChangeHandler() {

      @Override
      public void onChange(ChangeEvent event) {
        listBoxSearchField(searchAdvancedFields.getSelectedValue());
        SearchFieldPanel.this.onChange();
      }
    });

    panel.addStyleName("search-field");
    leftPanel.addStyleName("search-field-left-panel");
    inputPanel.addStyleName("search-field-input-panel");
    inputPanel.addStyleName("full_width");
    remove.addStyleName("search-field-remove");
    fieldLabel.addStyleName("search-field-label");
    fieldBox.addStyleName("form-listbox");
    searchAdvancedFields.addStyleName("form-listbox");
    duplicateWarningPanel.addStyleName("search-field-warning-panel");
    duplicateWarningLabel.addStyleName("search-field-warning-label");
    duplicateWarningPanel.setVisible(false);

    inputText.addStyleName("form-textbox");
    inputDateBox.addStyleName("form-textbox form-textbox-small form-textbox-date");
    inputDateBoxFrom.addStyleName("form-textbox form-textbox-date");
    inputDateBoxTo.addStyleName("form-textbox form-textbox-date");
    inputNumeric.addStyleName("form-textbox form-textbox-small");
    inputNumericFrom.addStyleName("form-textbox");
    inputNumericTo.addStyleName("form-textbox");
    inputStorageSizeFrom.addStyleName("form-textbox");
    inputStorageSizeTo.addStyleName("form-textbox");
    inputStorageSizeList.addStyleName("form-listbox");
    inputCheckBox.addStyleName("form-checkbox");
    inputControlled.addStyleName("form-controlled");
  }

  public SearchField getSearchField() {
    return searchField;
  }

  public void setSearchField(SearchField searchField) {
    this.searchField = searchField;

    if (searchField.getTerms() != null) {
      inputControlled.clear();
      for (Tree<String> term : searchField.getTerms().getChildren()) {
        inputControlled.addItem(term.getLabel(), term.getValue());
      }
    }

  }

  public void setSearchAdvancedFields(ListBox searchAdvancedFieldOptions) {
    ListboxUtils.copyValues(searchAdvancedFieldOptions, searchAdvancedFields);
  }

  public void setSearchFields(Map<String, SearchField> searchFields) {
    this.searchFields = searchFields;
  }

  public void selectSearchField(String field) {
    ListboxUtils.select(searchAdvancedFields, field);
    listBoxSearchField(field);
  }

  public void selectFirstSearchField() {
    if (searchAdvancedFields.getItemCount() > 0) {
      listBoxSearchField(searchAdvancedFields.getValue(0));
    }
  }

  public String getFirstSearchField() {
    String searchField = null;
    if (searchAdvancedFields.getItemCount() > 0) {
      searchField = searchAdvancedFields.getValue(0);
    }
    return searchField;
  }

  public ListBox getAdvancedFieldBox() {
    return searchAdvancedFields;
  }

  public void addRemoveClickHandler(ClickHandler clickHandler) {
    remove.addClickHandler(clickHandler);
  }

  public String getField() {
    return searchAdvancedFields.getSelectedValue();
  }

  /**
   * Builds the filter for this field from its input, delegating to the builder
   * of the field's type.
   *
   * @return the filter, or {@code null} if the input is not filled.
   */
  public FilterParameter getFilter() {
    String type = searchField.getType();

    if (type.equals(RodaConstants.SEARCH_FIELD_TYPE_NESTED_GROUP)) {
      return getNestedGroupFilter();
    } else if (type.equals(RodaConstants.SEARCH_FIELD_TYPE_DATE)) {
      return getDateFilter();
    } else if (type.equals(RodaConstants.SEARCH_FIELD_TYPE_DATE_INTERVAL)) {
      return getDateIntervalFilter();
    } else if (type.equals(RodaConstants.SEARCH_FIELD_TYPE_NUMERIC)) {
      return getNumericFilter();
    } else if (type.equals(RodaConstants.SEARCH_FIELD_TYPE_NUMERIC_INTERVAL)) {
      return getNumericIntervalFilter();
    } else if (type.equals(RodaConstants.SEARCH_FIELD_TYPE_STORAGE)) {
      return getStorageFilter();
    } else if (type.equals(RodaConstants.SEARCH_FIELD_TYPE_BOOLEAN)) {
      return getBooleanFilter();
    } else if (type.equals(RodaConstants.SEARCH_FIELD_TYPE_SUGGEST)) {
      return getSuggestFilter();
    } else if (type.equals(RodaConstants.SEARCH_FIELD_TYPE_CONTROLLED)) {
      return getControlledFilter();
    } else {
      return getTextFilter();
    }
  }

  private FilterParameter getNestedGroupFilter() {
    return inputNestedGroup != null ? inputNestedGroup.getFilter() : null;
  }

  private FilterParameter getDateFilter() {
    List<String> indexFields = searchField.getSearchFields();
    if (indexFields == null || indexFields.isEmpty() || !dateValid(inputDateBox)) {
      return null;
    }
    String field = indexFields.get(0);
    return new DateIntervalFilterParameter(field, field, Humanize.parseCivilDate(inputDateBox.getValue()),
      Humanize.parseCivilDate(inputDateBox.getValue()), RodaConstants.DateGranularity.DAY, 0);
  }

  private FilterParameter getDateIntervalFilter() {
    List<String> indexFields = searchField.getSearchFields();
    if (indexFields == null || indexFields.isEmpty() || !dateIntervalValid(inputDateBoxFrom, inputDateBoxTo)) {
      return null;
    }
    String fieldFrom = indexFields.get(0);
    String fieldTo = indexFields.size() >= 2 ? indexFields.get(1) : fieldFrom;
    return new DateIntervalFilterParameter(fieldFrom, fieldTo, Humanize.parseCivilDate(inputDateBoxFrom.getValue()),
      Humanize.parseCivilDate(inputDateBoxTo.getValue()), RodaConstants.DateGranularity.DAY, 0);
  }

  private FilterParameter getNumericFilter() {
    List<String> indexFields = searchField.getSearchFields();
    if (indexFields == null || indexFields.isEmpty() || !valid(inputNumeric)) {
      return null;
    }
    String field = indexFields.get(0);
    return new BasicSearchFilterParameter(field, inputNumeric.getValue());
  }

  private FilterParameter getNumericIntervalFilter() {
    List<String> indexFields = searchField.getSearchFields();
    if (indexFields == null || indexFields.isEmpty() || !intervalValid(inputNumericFrom, inputNumericTo)) {
      return null;
    }
    String field = indexFields.get(0);
    return new LongRangeFilterParameter(field, inputNumericFrom.getValue(), inputNumericTo.getValue());
  }

  private FilterParameter getStorageFilter() {
    List<String> indexFields = searchField.getSearchFields();
    if (indexFields == null || indexFields.isEmpty() || !intervalValid(inputStorageSizeFrom, inputStorageSizeTo)) {
      return null;
    }
    String field = indexFields.get(0);
    return new LongRangeFilterParameter(field,
      Humanize.parseFileSize(inputStorageSizeFrom.getValue(), inputStorageSizeList.getSelectedValue()),
      Humanize.parseFileSize(inputStorageSizeTo.getValue(), inputStorageSizeList.getSelectedValue()));
  }

  private FilterParameter getBooleanFilter() {
    List<String> indexFields = searchField.getSearchFields();
    if (indexFields == null || indexFields.isEmpty() || !valid(inputCheckBox)) {
      return null;
    }
    String field = indexFields.get(0);
    return new SimpleFilterParameter(field, Boolean.toString(inputCheckBox.getValue()));
  }

  private FilterParameter getSuggestFilter() {
    List<String> indexFields = searchField.getSearchFields();
    if (indexFields == null || indexFields.isEmpty() || !valid(inputSearchSuggestBox)) {
      return null;
    }
    String field = indexFields.get(0);
    return new SimpleFilterParameter(
      inputSearchSuggestBox.isAllowPartial() ? field + RodaConstants.INDEX_SEARCH_SUFFIX : field,
      inputSearchSuggestBox.getValue());
  }

  private FilterParameter getControlledFilter() {
    List<String> indexFields = searchField.getSearchFields();
    if (indexFields == null || indexFields.isEmpty()) {
      return null;
    }
    String field = indexFields.get(0);
    return new SimpleFilterParameter(field, inputControlled.getSelectedValue());
  }

  private FilterParameter getTextFilter() {
    List<String> indexFields = searchField.getSearchFields();
    if (indexFields == null || indexFields.isEmpty() || !valid(inputText)) {
      return null;
    }
    String field = indexFields.get(0);
    return new BasicSearchFilterParameter(field, inputText.getValue());
  }

  public void listBoxSearchField(String field) {
    SearchField searchField = searchFields.get(field);
    setSearchField(searchField);

    leftPanel.clear();
    leftPanel.add(searchAdvancedFields);
    leftPanel.add(inputPanel);
    setInputPanel(searchField.getType(), searchField.getLabel());
    panel.add(remove);
    panel.add(duplicateWarningPanel);
    duplicateWarningPanel.setWidget(duplicateWarningLabel);
    panel.removeStyleName("full_width");
  }

  public void simpleSearchField(String field, String label, String type, Tree<String> terms) {
    List<String> searchFields = new ArrayList<>();
    searchFields.add(field);
    setSearchField(new SearchField(field, searchFields, label, type, terms));

    fieldLabel.setText(label);
    leftPanel.clear();
    leftPanel.add(fieldBox);
    leftPanel.add(inputPanel);
    setInputPanel(type, label);
    panel.add(remove);
    panel.removeStyleName("full_width");
  }

  private void setInputPanel(String type, String label) {
    inputPanel.clear();
    inputPanel.removeStyleName("full_width");
    inputNestedGroup = null;

    if (type.equals(RodaConstants.SEARCH_FIELD_TYPE_NESTED_GROUP)) {
      inputNestedGroup = new NestedSearchGroupPanel(classSimpleName, searchField, innerKeydownHandler);
      inputPanel.add(inputNestedGroup);
      inputPanel.addStyleName("full_width");
    } else if (type.equals(RodaConstants.SEARCH_FIELD_TYPE_DATE)) {
      inputPanel.add(inputDateBox);
      inputDateBox.getElement().setAttribute("title", label);
    } else if (type.equals(RodaConstants.SEARCH_FIELD_TYPE_DATE_INTERVAL)) {
      inputPanel.add(inputDateBoxFromLabel);
      inputPanel.add(inputDateBoxFrom);
      inputPanel.add(inputDateBoxToLabel);
      inputPanel.add(inputDateBoxTo);
      inputDateBoxFrom.getElement().setAttribute("title", label + " (" + messages.dateRangeFieldFrom() + ")");
      inputDateBoxTo.getElement().setAttribute("title", label + " (" + messages.dateRangeFieldTo() + ")");
    } else if (type.equals(RodaConstants.SEARCH_FIELD_TYPE_NUMERIC)) {
      inputPanel.add(inputNumeric);
      inputPanel.getElement().setAttribute("title", label);
    } else if (type.equals(RodaConstants.SEARCH_FIELD_TYPE_NUMERIC_INTERVAL)) {
      inputPanel.add(inputNumericFromLabel);
      inputPanel.add(inputNumericFrom);
      inputPanel.add(inputNumericToLabel);
      inputPanel.add(inputNumericTo);
      inputDateBoxFrom.getElement().setAttribute("title", label + " (" + messages.dateRangeFieldFrom() + ")");
      inputDateBoxTo.getElement().setAttribute("title", label + " (" + messages.dateRangeFieldTo() + ")");
    } else if (type.equals(RodaConstants.SEARCH_FIELD_TYPE_STORAGE)) {
      inputPanel.add(inputStorageSizeFromLabel);
      inputPanel.add(inputStorageSizeFrom);
      inputPanel.add(inputStorageSizeToLabel);
      inputPanel.add(inputStorageSizeTo);
      inputPanel.add(inputStorageSizeList);
      inputStorageSizeFrom.getElement().setAttribute("title", label + " (" + messages.dateRangeFieldFrom() + ")");
      inputStorageSizeTo.getElement().setAttribute("title", label + " (" + messages.dateRangeFieldTo() + ")");
    } else if (type.equals(RodaConstants.SEARCH_FIELD_TYPE_BOOLEAN)) {
      inputPanel.add(inputCheckBox);
      inputCheckBox.getElement().setAttribute("title", label);
    } else if (type.equals(RodaConstants.SEARCH_FIELD_TYPE_SUGGEST)) {

    } else if (type.equals(RodaConstants.SEARCH_FIELD_TYPE_CONTROLLED)) {
      inputPanel.add(inputControlled);
      inputControlled.getElement().setAttribute("title", label);
    } else {
      inputPanel.add(inputText);
      inputText.getElement().setAttribute("title", label);
      inputPanel.addStyleName("full_width");
    }
  }

  public void addInputSearchSuggestBox(SearchSuggestBox<?> searchSuggestBox) {
    this.inputSearchSuggestBox = searchSuggestBox;
    inputPanel.add(searchSuggestBox);
    inputSearchSuggestBox.addStyleName("form-textbox");
    inputPanel.addStyleName("full_width");
  }

  private TextBox createDateTextBox(String placeholder, KeyDownHandler keyDownHandler) {
    TextBox textBox = new TextBox();
    textBox.getElement().setAttribute("type", "date");
    textBox.getElement().setPropertyString("placeholder", placeholder);
    textBox.addKeyDownHandler(keyDownHandler);
    return textBox;
  }

  private boolean dateIntervalValid(TextBox inputFrom, TextBox inputTo) {
    return dateValid(inputFrom) || dateValid(inputTo);
  }

  private boolean dateValid(TextBox input) {
    return input.getValue() != null && !input.getValue().trim().isEmpty();
  }

  private boolean valid(TextBox input) {
    return !input.getValue().isEmpty();
  }

  private boolean valid(SearchSuggestBox<?> input) {
    return input != null && !input.getValue().isEmpty();
  }

  private boolean valid(CheckBox input) {
    return input.getValue();
  }

  private boolean intervalValid(TextBox inputFrom, TextBox inputTo) {
    try {
      if (!inputFrom.getValue().isEmpty() || !inputTo.getValue().isEmpty()) {
        return true;
      }
    } catch (Exception e) {
      // do nothing
    }

    return false;
  }

  @Override
  public HandlerRegistration addValueChangeHandler(ValueChangeHandler<String> handler) {
    return addHandler(handler, ValueChangeEvent.getType());
  }

  public HandlerRegistration addListBoxChangeHandler(ChangeHandler handler) {
    return searchAdvancedFields.addChangeHandler(handler);
  }

  protected void onChange() {
    ValueChangeEvent.fire(this, searchField.getId());
  }

  public void setWarningVisible(boolean visible) {
    setWarningVisible(visible, null);
  }

  public void setWarningVisible(boolean visible, String field) {
    duplicateWarningPanel.setVisible(visible);

    if (visible) {
      duplicateWarningLabel.setText(messages.searchDuplicateWarningMessage(field));
      panel.removeStyleName("search-field");
      panel.addStyleName("search-field-warning");
    } else {
      panel.removeStyleName("search-field-warning");
      panel.addStyleName("search-field");
    }
  }
}
