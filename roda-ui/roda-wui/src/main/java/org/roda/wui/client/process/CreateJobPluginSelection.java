/**
 * The contents of this file are subject to the license and copyright
 * detailed in the LICENSE file at the root of the source
 * tree and available online at
 *
 * https://github.com/keeps/roda
 */
package org.roda.wui.client.process;

import com.google.gwt.core.client.GWT;
import com.google.gwt.uibinder.client.UiBinder;
import com.google.gwt.uibinder.client.UiField;
import com.google.gwt.user.client.ui.Composite;
import com.google.gwt.user.client.ui.Widget;
import org.roda.core.data.v2.jobs.PluginInfo;
import org.roda.core.data.v2.jobs.PluginInfoList;
import org.roda.core.data.v2.jobs.PluginParameter;
import org.roda.wui.client.browse.tabs.JobPluginActionsTab;
import org.roda.wui.common.client.widgets.Toast;

import config.i18n.client.ClientMessages;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * @author Miguel Guimarães <mguimaraes@keep.pt>
 */

public class CreateJobPluginSelection extends Composite {

  private static final MyUiBinder uiBinder = GWT.create(MyUiBinder.class);
  private static final ClientMessages messages = GWT.create(ClientMessages.class);

  @UiField
  JobPluginActionsTab tabs;

  public CreateJobPluginSelection(PluginInfoList pluginInfoList) {
    initWidget(uiBinder.createAndBindUi(this));

    tabs.init(pluginInfoList, true);
  }

  public CreateJobPluginSelection(PluginInfoList pluginInfoList, String selectedClass, boolean showMarketplaceTab) {
    initWidget(uiBinder.createAndBindUi(this));

    tabs.init(pluginInfoList, selectedClass, showMarketplaceTab);
  }

  public PluginInfo getSelectedPlugin() {
    return tabs.getSelectedPlugin();
  }

  public Map<String, String> getPluginParameters() {
    return tabs.getPluginParameters();
  }

  public boolean validatePluginParameters() {
    List<PluginParameter> invalid = tabs.getInvalidPluginParameters();
    if (invalid.isEmpty()) {
      return true;
    }

    List<String> names = invalid.stream().map(PluginParameter::getName).collect(Collectors.toList());
    Toast.showError(messages.processNewInvalidParametersDialogTitle(),
      messages.processNewInvalidParametersDialogMessage(names));
    return false;
  }

  public void setOnPluginSelected(Consumer<PluginInfo> handler) {
    tabs.setOnPluginSelected(handler);
  }

  public void setOnStartJobCallback(Runnable callback) {
    tabs.setOnStartJobCallback(callback);
  }

  public void setOnCancelJobCallback(Runnable callback) {
    tabs.setOnCancelJobCallback(callback);
  }

  public interface MyUiBinder extends UiBinder<Widget, CreateJobPluginSelection> {
  }
}
