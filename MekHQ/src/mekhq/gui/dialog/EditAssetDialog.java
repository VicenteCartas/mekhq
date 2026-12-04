/*
 * Copyright (c) 2009 Jay Lawson (jaylawson39 at yahoo.com). All rights reserved.
 * Copyright (C) 2013-2025 The MegaMek Team. All Rights Reserved.
 *
 * This file is part of MekHQ.
 *
 * MekHQ is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License (GPL),
 * version 3 or (at your option) any later version,
 * as published by the Free Software Foundation.
 *
 * MekHQ is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty
 * of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * A copy of the GPL should have been included with this project;
 * if not, see <https://www.gnu.org/licenses/>.
 *
 * NOTICE: The MegaMek organization is a non-profit group of volunteers
 * creating free software for the BattleTech community.
 *
 * MechWarrior, BattleMech, `Mech and AeroTech are registered trademarks
 * of The Topps Company, Inc. All Rights Reserved.
 *
 * Catalyst Game Labs and the Catalyst Game Labs logo are trademarks of
 * InMediaRes Productions, LLC.
 *
 * MechWarrior Copyright Microsoft Corporation. MekHQ was created under
 * Microsoft's "Game Content Usage Rules"
 * <https://www.xbox.com/en-US/developers/rules> and it is not endorsed by or
 * affiliated with Microsoft.
 */
package mekhq.gui.dialog;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.util.ResourceBundle;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.WindowConstants;

import megamek.client.ui.comboBoxes.MMComboBox;
import megamek.client.ui.design.swing.TokenButtons;
import megamek.client.ui.design.swing.TokenDialogPane.Width;
import megamek.client.ui.design.swing.TokenDialogs;
import megamek.client.ui.design.swing.TokenFormField;
import megamek.client.ui.design.swing.TokenLafDefaults;
import megamek.client.ui.preferences.JWindowPreference;
import megamek.client.ui.preferences.PreferencesNode;
import megamek.logging.MMLogger;
import mekhq.MekHQ;
import mekhq.campaign.finances.Asset;
import mekhq.campaign.finances.enums.FinancialTerm;
import mekhq.gui.utilities.JMoneyTextField;

/**
 * @author Taharqa
 */
public class EditAssetDialog extends JDialog {
    private static final MMLogger LOGGER = MMLogger.create(EditAssetDialog.class);

    private final Asset asset;

    private JTextField txtName;
    private JMoneyTextField assetValueField;
    private JMoneyTextField assetIncomeField;
    private TokenFormField valueFormField;
    private TokenFormField incomeFormField;
    private MMComboBox<FinancialTerm> choiceSchedule;
    boolean cancelled;
    private final boolean cardForm;
    private JPanel panFields;
    private JPanel cardBody;

    private final transient ResourceBundle resourceMap = ResourceBundle.getBundle("mekhq.resources.EditAssetDialog",
          MekHQ.getMHQOptions().getLocale());

    public EditAssetDialog(final JFrame frame, final Asset asset) {
        super(frame, true);
        this.asset = asset;
        cardForm = TokenLafDefaults.isActive();
        cancelled = false;
        initComponents();
        setLocationRelativeTo(frame);
        setUserPreferences();
    }

    private void initComponents() {
        setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        getContentPane().setLayout(new BorderLayout());
        panFields = new JPanel(new GridBagLayout());
        getContentPane().add(panFields, BorderLayout.CENTER);

        GridBagConstraints gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.gridwidth = 1;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.insets = new Insets(5, 5, 5, 5);
        panFields.add(new JLabel(resourceMap.getString("labelName.text")), gridBagConstraints);

        txtName = new JTextField();
        txtName.setText(asset.getName());
        txtName.setMinimumSize(new Dimension(150, 28));
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.gridwidth = 1;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.insets = new Insets(5, 5, 5, 5);
        panFields.add(txtName, gridBagConstraints);

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 1;
        gridBagConstraints.gridwidth = 1;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.insets = new Insets(5, 5, 5, 5);
        panFields.add(new JLabel(resourceMap.getString("labelValue.text")), gridBagConstraints);

        assetValueField = new JMoneyTextField();
        assetValueField.setMoney(asset.getValue());
        assetValueField.setToolTipText(resourceMap.getString("assetValueField.toolTipText"));
        assetValueField.setName("assetValueField");
        assetValueField.setMinimumSize(new Dimension(150, 28));
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 1;
        gridBagConstraints.gridwidth = 1;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.insets = new Insets(5, 5, 5, 5);
        panFields.add(assetValueField, gridBagConstraints);

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 2;
        gridBagConstraints.gridwidth = 1;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.insets = new Insets(5, 5, 5, 5);
        panFields.add(new JLabel(resourceMap.getString("labelIncome.text")), gridBagConstraints);

        assetIncomeField = new JMoneyTextField();
        assetIncomeField.setMoney(asset.getIncome());
        assetIncomeField.setToolTipText(resourceMap.getString("assetIncomeField.toolTipText"));
        assetIncomeField.setName("assetIncomeField");
        assetIncomeField.setMinimumSize(new Dimension(150, 28));
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 2;
        gridBagConstraints.gridwidth = 1;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.insets = new Insets(5, 5, 5, 5);
        panFields.add(assetIncomeField, gridBagConstraints);

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 3;
        gridBagConstraints.gridwidth = 1;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.insets = new Insets(5, 5, 5, 5);
        panFields.add(new JLabel(resourceMap.getString("labelSchedule.text")), gridBagConstraints);

        choiceSchedule = new MMComboBox<>("choiceSchedule", FinancialTerm.values());
        choiceSchedule.setSelectedItem(asset.getFinancialTerm());
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 3;
        gridBagConstraints.gridwidth = 1;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.insets = new Insets(5, 5, 5, 5);
        panFields.add(choiceSchedule, gridBagConstraints);

        JButton btnOK = TokenButtons.primaryStyle(new JButton());
        btnOK.setText(resourceMap.getString("btnOK.text"));
        btnOK.setActionCommand(resourceMap.getString("btnOK.actionCommand"));
        btnOK.setName("btnOK");
        btnOK.addActionListener(this::btnOKActionPerformed);
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 4;
        gridBagConstraints.gridwidth = 1;
        gridBagConstraints.anchor = GridBagConstraints.EAST;
        gridBagConstraints.insets = new Insets(5, 5, 5, 5);
        if (!cardForm) {
            panFields.add(btnOK, gridBagConstraints);
        }

        JButton btnClose = new JButton();
        btnClose.setText(resourceMap.getString("btnClose.text"));
        btnClose.setActionCommand(resourceMap.getString("btnClose.actionCommand"));
        btnClose.setName("btnClose");
        btnClose.addActionListener(this::btnCloseActionPerformed);
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 4;
        gridBagConstraints.gridwidth = 1;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.insets = new Insets(5, 5, 5, 5);
        if (!cardForm) {
            panFields.add(btnClose, gridBagConstraints);
        }

        if (cardForm) {
            // The card shows the same inputs with their labels above them
            valueFormField = new TokenFormField(resourceMap.getString("labelValue.text"), assetValueField);
            incomeFormField = new TokenFormField(resourceMap.getString("labelIncome.text"), assetIncomeField);
            cardBody = TokenFormField.column(new TokenFormField(resourceMap.getString("labelName.text"), txtName),
                  TokenFormField.row(valueFormField, incomeFormField),
                  new TokenFormField(resourceMap.getString("labelSchedule.text"), choiceSchedule));
        }
        pack();
    }

    /**
     * These need to be migrated to the Suite Constants / Suite Options Setup
     */
    private void setUserPreferences() {
        try {
            PreferencesNode preferences = MekHQ.getMHQPreferences().forClass(EditAssetDialog.class);
            this.setName("dialog");
            preferences.manage(new JWindowPreference(this));
        } catch (Exception ex) {
            LOGGER.error("Failed to set user preferences", ex);
        }
    }

    private void btnOKActionPerformed(ActionEvent evt) {
        save();
        setVisible(false);
    }

    private boolean save() {
        if (valueFormField != null) {
            String error = resourceMap.getString("amountInvalid.error");
            boolean valueValid = assetValueField.checkAmount(valueFormField, error);
            boolean incomeValid = assetIncomeField.checkAmount(incomeFormField, error);
            if (!valueValid || !incomeValid) {
                return false;
            }
        }
        asset.setName(txtName.getText());
        try {
            asset.setValue(assetValueField.getMoney());
        } catch (Exception ignored) {

        }
        try {
            asset.setIncome(assetIncomeField.getMoney());
        } catch (Exception ignored) {

        }

        asset.setFinancialTerm(choiceSchedule.getSelectedItem());
        return true;
    }

    /**
     * Under a MegaMek theme a modal dialog shows as a card over the window in use, so it can't hide behind it, and
     * waits like a modal dialog.
     */
    @Override
    public void setVisible(boolean visible) {
        if (visible && cardForm) {
            boolean confirmed = TokenDialogs.form(getOwner(), getTitle(), Width.MEDIUM, cardBody, resourceMap.getString("btnOK.text"), this::save);
            cancelled = !confirmed;
            return;
        }
        super.setVisible(visible);
    }

    private void btnCloseActionPerformed(ActionEvent evt) {
        cancelled = true;
        this.setVisible(false);
    }

    public boolean wasCancelled() {
        return cancelled;
    }
}
