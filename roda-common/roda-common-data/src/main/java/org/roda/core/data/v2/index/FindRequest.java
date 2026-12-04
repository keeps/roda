/**
 * The contents of this file are subject to the license and copyright
 * detailed in the LICENSE file at the root of the source
 * tree and available online at
 *
 * https://github.com/keeps/roda
 */
package org.roda.core.data.v2.index;

import java.io.Serial;
import java.util.Collections;
import java.util.List;

import org.roda.core.data.v2.index.collapse.Collapse;
import org.roda.core.data.v2.index.facet.Facets;
import org.roda.core.data.v2.index.filter.Filter;
import org.roda.core.data.v2.index.sort.Sorter;
import org.roda.core.data.v2.index.sublist.Sublist;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;

import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.annotation.JsonPOJOBuilder;

/**
 * A request to a find operation.
 *
 * @author Rui Castro <rui.castro@gmail.com>
 */
@JsonDeserialize(builder = FindRequest.FindRequestBuilder.class)
public class FindRequest extends CountRequest {

  @Serial
  private static final long serialVersionUID = 5997470558754294987L;

  /** Sorter. */
  @JsonProperty("sorter")
  private Sorter sorter;
  /** Sublist (paging). */
  @JsonProperty("sublist")
  private Sublist sublist;
  /** Facets to return. */
  @JsonProperty("facets")
  private Facets facets;
  /** For CSV results, export only facets? */
  @JsonProperty("exportFacets")
  private boolean exportFacets;
  /** The filename for exported CSV. */
  @JsonProperty("filename")
  private String filename;
  /** The index fields to return and use to construct the indexed object. */
  @JsonProperty("fieldsToReturn")
  private List<String> fieldsToReturn;
  /** Whether to request search highlighting for the results. */
  @JsonProperty("highlighting")
  private boolean highlighting;
  /** The index fields to request search highlighting for. */
  @JsonProperty("highlightedFields")
  private List<String> highlightedFields;
  /** The filter querying options for collapsing results */
  @JsonProperty("collapse")
  private Collapse collapse;
  @JsonProperty("children")
  private boolean children;
  @JsonProperty("childrenFieldsToReturn")
  private List<String> childrenFieldsToReturn;
  @JsonProperty("childrenLimit")
  private Long childrenLimit;
  @JsonProperty("childrenFilter")
  private Filter childrenFilter;

  public FindRequest() {
    super();
    this.sorter = Sorter.NONE;
    this.sublist = new Sublist(0, 10);
    this.facets = Facets.NONE;
    this.fieldsToReturn = Collections.emptyList();
  }

  // Private constructor for Jackson deserialization
  private FindRequest(FindRequestBuilder builder) {
    super(builder.filter, builder.onlyActive);
    this.sorter = builder.sorter;
    this.sublist = builder.sublist;
    this.facets = builder.facets;
    this.exportFacets = builder.exportFacets;
    this.filename = builder.filename;
    this.fieldsToReturn = builder.fieldsToReturn;
    this.highlighting = builder.highlighting;
    this.highlightedFields = builder.highlightedFields;
    this.collapse = builder.collapse;
    this.children = builder.children;
    this.childrenFieldsToReturn = builder.childrenFieldsToReturn;
    this.childrenLimit = builder.childrenLimit;
    this.childrenFilter = builder.childrenFilter;
  }

  @JsonCreator
  public static FindRequestBuilder getBuilder(final Filter filter, boolean onlyActive) {
    return new FindRequestBuilder(filter, onlyActive);
  }

  public Sorter getSorter() {
    return sorter;
  }

  public void setSorter(Sorter sorter) {
    this.sorter = sorter;
  }

  public Sublist getSublist() {
    return sublist;
  }

  public void setSublist(Sublist sublist) {
    this.sublist = sublist;
  }

  public Facets getFacets() {
    return facets;
  }

  public void setFacets(Facets facets) {
    this.facets = facets;
  }

  public boolean isExportFacets() {
    return exportFacets;
  }

  public void setExportFacets(boolean exportFacets) {
    this.exportFacets = exportFacets;
  }

  public String getFilename() {
    return filename;
  }

  public void setFilename(String filename) {
    this.filename = filename;
  }

  public List<String> getFieldsToReturn() {
    return fieldsToReturn;
  }

  public void setFieldsToReturn(List<String> fieldsToReturn) {
    this.fieldsToReturn = fieldsToReturn;
  }

  public boolean isHighlighting() {
    return highlighting;
  }

  public void setHighlighting(boolean highlighting) {
    this.highlighting = highlighting;
  }

  public List<String> getHighlightedFields() {
    return highlightedFields;
  }

  public void setHighlightedFields(List<String> highlightedFields) {
    this.highlightedFields = highlightedFields;
  }

  public Collapse getCollapse() {
    return collapse;
  }

  public void setCollapse(Collapse collapse) {
    this.collapse = collapse;
  }

  public boolean getChildren() {
    return children;
  }

  public void setChildren(boolean children) {
    this.children = children;
  }

  public List<String> getChildrenFieldsToReturn() {
    return childrenFieldsToReturn;
  }

  public void setChildrenFieldsToReturn(List<String> childrenFieldsToReturn) {
    this.childrenFieldsToReturn = childrenFieldsToReturn;
  }

  public Long getChildrenLimit() {
    return childrenLimit;
  }

  public void setChildrenLimit(Long childrenLimit) {
    this.childrenLimit = childrenLimit;
  }

  public Filter getChildrenFilter() {
    return childrenFilter;
  }

  public void setChildrenFilter(Filter childrenFilter) {
    this.childrenFilter = childrenFilter;
  }

  @JsonPOJOBuilder
  public static class FindRequestBuilder {
    private final Filter filter;
    private final boolean onlyActive;
    private Sorter sorter;
    private Sublist sublist;
    private Facets facets;
    private boolean exportFacets;
    private String filename = null;
    private List<String> fieldsToReturn;
    private boolean highlighting;
    private List<String> highlightedFields;
    private Collapse collapse;
    private boolean children;
    private List<String> childrenFieldsToReturn;
    private Long childrenLimit;
    private Filter childrenFilter;

    public FindRequestBuilder(@JsonProperty("filter") final Filter filter,
      @JsonProperty("onlyActive") boolean onlyActive) {
      // mandatory
      this.filter = filter;
      this.onlyActive = onlyActive;
      // optional with defaults if not set
      this.sorter = Sorter.NONE;
      this.sublist = new Sublist(0, 10);
      this.facets = Facets.NONE;
      this.exportFacets = false;
      this.fieldsToReturn = Collections.emptyList();
      this.highlighting = false;
      this.highlightedFields = Collections.emptyList();
      this.collapse = null;
      this.children = false;
    }

    public FindRequest build() {
      return new FindRequest(this);
    }

    public FindRequestBuilder withSorter(Sorter sorter) {
      this.sorter = sorter;
      return this;
    }

    public FindRequestBuilder withSublist(Sublist sublist) {
      this.sublist = sublist;
      return this;
    }

    public FindRequestBuilder withFacets(Facets facets) {
      this.facets = facets;
      return this;
    }

    public FindRequestBuilder withExportFacets(boolean exportFacets) {
      this.exportFacets = exportFacets;
      return this;
    }

    public FindRequestBuilder withFilename(String filename) {
      this.filename = filename;
      return this;
    }

    public FindRequestBuilder withFieldsToReturn(List<String> fieldsToReturn) {
      this.fieldsToReturn = fieldsToReturn;
      return this;
    }

    public FindRequestBuilder withHighlighting(boolean highlighting) {
      this.highlighting = highlighting;
      return this;
    }

    public FindRequestBuilder withHighlightedFields(List<String> highlightedFields) {
      this.highlightedFields = highlightedFields;
      return this;
    }

    public FindRequestBuilder withCollapse(Collapse collapse) {
      this.collapse = collapse;
      return this;
    }

    public FindRequestBuilder withChildren(boolean children) {
      this.children = children;
      return this;
    }

    public FindRequestBuilder withChildrenFieldsToReturn(List<String> childrenFieldsToReturn) {
      this.childrenFieldsToReturn = childrenFieldsToReturn;
      return this;
    }

    public FindRequestBuilder withChildrenLimit(Long childrenLimit) {
      this.childrenLimit = childrenLimit;
      return this;
    }

    public FindRequestBuilder withChildrenFilter(Filter childrenFilter) {
      this.childrenFilter = childrenFilter;
      return this;
    }
  }
}
