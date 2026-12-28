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
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

import org.roda.core.data.common.RodaConstants;
import org.roda.core.data.v2.jobs.PreservationActionInfo;
import org.roda.core.data.v2.user.Group;
import org.roda.core.data.v2.user.RODAMember;
import org.roda.wui.client.common.actions.Actionable;
import org.roda.wui.client.common.actions.RODAMemberAction;
import org.roda.wui.client.common.actions.RODAMemberActions;
import org.roda.wui.client.common.actions.RODAMemberToolbarActions;
import org.roda.wui.client.common.actions.model.ActionableObject;
import org.roda.wui.client.common.actions.widgets.ActionableWidgetBuilder;
import org.roda.wui.client.common.panels.GenericMetadataCardPanel;
import org.roda.wui.client.common.utils.PermissionClientUtils;
import org.roda.wui.client.services.Services;
import org.roda.wui.common.client.widgets.Toast;

import com.google.gwt.core.client.GWT;
import com.google.gwt.i18n.client.LocaleInfo;
import com.google.gwt.user.client.rpc.AsyncCallback;
import com.google.gwt.user.client.ui.Button;
import com.google.gwt.user.client.ui.FlowPanel;
import com.google.gwt.user.client.ui.Label;

import config.i18n.client.ClientMessages;

/**
 * The preservation actions a user or group may run: those given to them and,
 * for a user, those that come from their groups.
 */
public class RODAMemberPreservationActionsTab extends GenericMetadataCardPanel<RODAMember> {
  private static final ClientMessages messages = GWT.create(ClientMessages.class);

  private final AsyncCallback<Actionable.ActionImpact> parentActionCallback;
  private final boolean readOnly;
  private RODAMember member;

  public RODAMemberPreservationActionsTab(RODAMember member, AsyncCallback<Actionable.ActionImpact> actionCallback) {
    this(member, actionCallback, false);
  }

  public RODAMemberPreservationActionsTab(RODAMember member, AsyncCallback<Actionable.ActionImpact> actionCallback,
    boolean readOnly) {
    super();
    this.parentActionCallback = actionCallback;
    this.readOnly = readOnly;
    this.member = member;
    setData(member);
  }

  @Override
  protected FlowPanel createHeaderWidget(RODAMember member) {
    if (member == null || readOnly) {
      return null;
    }

    AsyncCallback<Actionable.ActionImpact> localCallback = new AsyncCallback<Actionable.ActionImpact>() {
      @Override
      public void onFailure(Throwable caught) {
        if (parentActionCallback != null) {
          parentActionCallback.onFailure(caught);
        }
      }

      @Override
      public void onSuccess(Actionable.ActionImpact result) {
        if (Actionable.ActionImpact.UPDATED.equals(result)) {
          refresh();
        } else if (parentActionCallback != null) {
          parentActionCallback.onSuccess(result);
        }
      }
    };

    return new ActionableWidgetBuilder<RODAMember>(RODAMemberToolbarActions.get()).withActionCallback(localCallback)
      .buildGroupedListWithObjects(new ActionableObject<>(member),
        List.of(RODAMemberAction.ADD_PRESERVATION_ACTIONS), List.of(RODAMemberAction.ADD_PRESERVATION_ACTIONS));
  }

  @Override
  protected void buildFields(RODAMember member) {
    if (member != null) {
      load();
    }
  }

  private void refresh() {
    Services services = new Services("Retrieve member", "get");
    CompletableFuture<RODAMember> memberFuture = member.isUser()
      ? services.<RODAMember> membersResource(s -> s.getUser(member.getId()))
      : services.<RODAMember> membersResource(s -> s.getGroup(member.getId()));
    memberFuture.whenComplete((updatedMember, error) -> {
      if (error != null) {
        Toast.showError(error.getMessage());
      } else {
        this.member = updatedMember;
        setData(updatedMember);
      }
    });
  }

  private void load() {
    String locale = LocaleInfo.getCurrentLocale().getLocaleName();
    Services services = new Services("Retrieve preservation actions", "get");
    services.membersResource(s -> s.retrievePreservationActions(locale)).whenComplete((actions, error) -> {
      if (error != null) {
        Toast.showError(error.getMessage());
      } else if (member.isUser()) {
        services.membersResource(s -> s.getUserGroups(member.getId())).whenComplete((groups, groupsError) -> {
          if (groupsError != null) {
            Toast.showError(groupsError.getMessage());
          } else {
            render(actions.getActions(), groups);
          }
        });
      } else {
        render(actions.getActions(), Set.of());
      }
    });
  }

  private void render(List<PreservationActionInfo> actions, Set<Group> groups) {
    metadataContainer.clear();
    List<PreservationActionInfo> sorted = new ArrayList<>(actions);
    sorted.sort(Comparator.comparing(a -> a.getPlugin().getName(), String.CASE_INSENSITIVE_ORDER));

    List<PreservationActionInfo> direct = sorted.stream()
      .filter(a -> member.getDirectRoles().contains(a.getRole())).collect(Collectors.toList());
    List<PreservationActionInfo> inherited = sorted.stream()
      .filter(a -> !member.getDirectRoles().contains(a.getRole()))
      .filter(a -> groups.stream().anyMatch(g -> g.getAllRoles().contains(a.getRole()))).collect(Collectors.toList());

    if (direct.isEmpty() && inherited.isEmpty()) {
      Label empty = new Label(messages.preservationActionsEmpty());
      empty.addStyleName("preservation-actions-empty");
      metadataContainer.add(empty);
      return;
    }

    boolean canRemove = !readOnly
      && PermissionClientUtils.hasPermissions(RodaConstants.PERMISSION_METHOD_REMOVE_PRESERVATION_ACTION_FROM_USER);

    for (PreservationActionInfo action : direct) {
      FlowPanel row = buildRow(action);
      if (canRemove) {
        Button remove = new Button(messages.removeButton());
        remove.addStyleName("btn btn-link btn-ban");
        remove.addClickHandler(event -> RODAMemberActions.removePreservationAction(member, action,
          new AsyncCallback<Actionable.ActionImpact>() {
            @Override
            public void onFailure(Throwable caught) {
              refresh();
            }

            @Override
            public void onSuccess(Actionable.ActionImpact result) {
              if (Actionable.ActionImpact.UPDATED.equals(result)) {
                refresh();
              }
            }
          }));
        row.add(remove);
      }
      metadataContainer.add(row);
    }

    for (PreservationActionInfo action : inherited) {
      FlowPanel row = buildRow(action);
      String groupNames = groups.stream().filter(g -> g.getAllRoles().contains(action.getRole()))
        .map(Group::getName).sorted().collect(Collectors.joining(", "));
      Label source = new Label(messages.preservationActionFromGroups(groupNames));
      source.addStyleName("preservation-action-source");
      row.add(source);
      metadataContainer.add(row);
    }
  }

  private FlowPanel buildRow(PreservationActionInfo action) {
    FlowPanel row = new FlowPanel();
    row.addStyleName("preservation-action-row");

    FlowPanel info = new FlowPanel();
    info.addStyleName("preservation-action-info");

    Label name = new Label(action.getPlugin().getName());
    name.addStyleName("plugin-list-item-new preservation-action-name");
    name.addStyleName(PreservationActionWidgets.categoryStyle(action.getPlugin()));
    info.add(name);
    info.add(PreservationActionWidgets.buildTags(action.getPlugin()));

    row.add(info);
    return row;
  }
}
