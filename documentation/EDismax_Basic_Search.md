# eDisMax basic search and highlighting

This page describes how to configure RODA to run the basic search with Solr's
[Extended DisMax (eDisMax)](https://solr.apache.org/guide/solr/latest/query-guide/edismax-query-parser.html) query
parser, and how to configure the search term highlighting that comes with it. The advanced search is not affected by any
of these properties.

With eDisMax enabled, you can:

- choose which index fields the basic search looks in, for each kind of object, instead of searching generically across
  the catch-all `search` index field;
- give some fields more weight than others, so that, for example, a match in the title ranks higher than a match in
  the description;
- highlight the matched words in the result lists, such that cells whose content matched the search are marked, and
  hovering
  them shows the matching excerpts with the search terms emphasised.

All of this is configured in the `roda-wui.properties` file.

## Summary of properties

| Property                                             | Description                                                                                     | Default                                 |
|------------------------------------------------------|-------------------------------------------------------------------------------------------------|-----------------------------------------|
| `ui.basicSearch.edismax.enabled`                     | Use eDisMax and highlighting in the basic search                                                | `false`                                 |
| `ui.basicSearch.fields.<Class>`                      | Names of the groups of fields searched for objects of `<Class>` (repeat the key for each group) | See **Default search fields**           |
| `ui.basicSearch.fields.<Class>.<group>.queryFields`  | Index fields of a group, each optionally followed by `^weight` (repeat the key for each field)  | See **Default search fields**           |
| `ui.highlight.tag.pre`                               | HTML placed before each highlighted term                                                        | `<b>`                                   |
| `ui.highlight.tag.post`                              | HTML placed after each highlighted term                                                         | `</b>`                                  |
| `ui.highlight.fragsize`                              | Approximate size, in characters, of each highlighted excerpt                                    | `50`                                    |
| `ui.highlight.maxAnalyzedChars`                      | How many characters of each field are scanned for matches                                       | `51200`                                 |
| `ui.lists.<list>.columns[].<column>.highlightField`  | Whether the column shows search highlights                                                      | `false` (see **Highlighting in lists**) |
| `ui.lists.<list>.columns[].<column>.highlightFields` | Index fields whose highlights belong to the column (repeat the key for each field)              | The fields the column shows             |

## Enabling eDisMax search

eDisMax search and highlighting are turned on and off together, with a single property:

```javaproperties
# Use eDisMax and highlighting in the basic search (default: false)
ui.basicSearch.edismax.enabled = true
```

When this property is `false`, the basic search works exactly as in previous versions of RODA and none of the other
properties on this page have any effect.

The basic search settings are read by the web interface, so they must be shared with it. The default configuration
already does so with the following line, which must be kept:

```javaproperties
ui.sharedProperties.whitelist.configuration.prefix = ui.basicSearch
```

## Choosing the fields to search

The fields searched are set per kind of object, using the simple name of its indexed class (`IndexedAIP`,
`IndexedRepresentation`, `IndexedFile`, `IndexedJob`, `IndexedReport`, `IndexedPreservationEvent`, `LogEntry`,
`Notification`, `TransferredResource`, `IndexedRisk`, `RiskIncidence`, `RepresentationInformation`,
`DisposalConfirmation`, etc.).

The fields of a class are organised in named groups. The basic search looks in all the query fields of
all the groups of the class being listed.

For example, to make the basic search over AIPs look only in their identifier, title and description:

```javaproperties
ui.basicSearch.fields.IndexedAIP = identifier
ui.basicSearch.fields.IndexedAIP = title
ui.basicSearch.fields.IndexedAIP = description

ui.basicSearch.fields.IndexedAIP.identifier.queryFields = id

ui.basicSearch.fields.IndexedAIP.title.queryFields = title

ui.basicSearch.fields.IndexedAIP.description.queryFields = description
```

A group can hold several fields. In the default configuration, for example, the `dates` group of AIPs searches both
the initial and the final date:

```javaproperties
ui.basicSearch.fields.IndexedAIP.dates.queryFields = dateInitial
ui.basicSearch.fields.IndexedAIP.dates.queryFields = dateFinal
```

The query fields are Solr field names, as they appear in the index. To search every indexed value as is done with
eDisMax disabled, include the catch-all `search` field:

```javaproperties
ui.basicSearch.fields.IndexedAIP = search
ui.basicSearch.fields.IndexedAIP.search.queryFields = search
```

If no fields are configured for a class, its basic search looks only in the catch-all `search` field.

### Weighting fields

Each query field can be followed by `^` and a weight, to make matches in that field count more (or less) when
ordering the results by score. Fields without a weight have weight 1.

```javaproperties
# Matches in the identifier count three times as much, matches in the title twice
# as much, and matches in the description half as much as normal
ui.basicSearch.fields.IndexedAIP.identifier.queryFields = id^3
ui.basicSearch.fields.IndexedAIP.title.queryFields = title^2
ui.basicSearch.fields.IndexedAIP.description.queryFields = description^0.5
ui.basicSearch.fields.IndexedAIP.search.queryFields = search
```

Weights only change the result scoring, never which results are found.

### Default search fields

The default configuration searches for each class can be found in the "Basic search settings" section
of
the [roda-wui.properties](https://github.com/keeps/roda/blob/master/roda-ui/roda-wui/src/main/resources/config/roda-wui.properties)
file. No weights are set by default.

## Highlighting

When eDisMax is enabled, the words that matched the basic search are highlighted in the result lists. A cell of a
highlighted column whose fields matched gets a coloured background, and hovering it shows a popup with the matching
excerpts, the search terms emphasised, followed by the full value of the highlighted fields.

### Highlight appearance

The following properties change how the excerpts are built:

```javaproperties
# HTML placed before and after each highlighted term in the excerpts (defaults: <b> and </b>)
ui.highlight.tag.pre = <b>
ui.highlight.tag.post = </b>

# Approximate size, in characters, of each excerpt (default: 50)
ui.highlight.fragsize = 50

# How many characters of each field are scanned to find matches (default: 51200)
ui.highlight.maxAnalyzedChars = 51200
```

The text of the excerpts is escaped, but the tags are inserted as they are, so they must be valid HTML as with the
preceding example.


### Highlighting in lists

Lists whose columns are configured in `roda-wui.properties` (the `ui.lists.*` properties, such as the AIP lists in
the search and browse pages) choose which columns are highlighted with the `highlightField` property:

```javaproperties
ui.lists.Search_AIPs.columns[] = title
ui.lists.Search_AIPs.columns[].title.field = title
ui.lists.Search_AIPs.columns[].title.header = ui.search.fields.IndexedAIP.title
ui.lists.Search_AIPs.columns[].title.sortBy = title_sort
# Show the search highlights of this column (default: false)
ui.lists.Search_AIPs.columns[].title.highlightField = true
```

By default, a highlighted column uses the highlights of the field it shows (for the built-in `default_*` columns,
the fields the column is built from). The `highlightFields` property sets other fields instead, repeating the key for
each one. For example, to also show matches in the description on the title column:

```javaproperties
ui.lists.Search_AIPs.columns[].title.highlightField = true
# Replaces the default, so the title must be listed too
ui.lists.Search_AIPs.columns[].title.highlightFields = title
ui.lists.Search_AIPs.columns[].title.highlightFields = description
```

Highlight fields must be exact Solr field names (wildcards are not supported), and the fields must be stored in the
index, otherwise Solr returns no highlights for them. The catch-all `search` field is not stored, so it cannot be
highlighted.

In the default configuration, the level, title, dates and representations columns of the AIP lists are highlighted.

Some lists are not configured through `ui.lists.*`. In these, the following columns are always highlighted when
eDisMax is enabled:

| List                       | Highlighted column |
|----------------------------|--------------------|
| Disseminations             | Title              |
| Jobs                       | Name               |
| Notifications              | Subject            |
| Preservation events        | Detail             |
| Representation information | Name               |
| Risks                      | Name               |