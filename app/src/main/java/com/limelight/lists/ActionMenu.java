package com.limelight.lists;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.drawable.Drawable;
import android.view.ContextMenu;
import android.view.MenuItem;
import android.view.View;

import androidx.appcompat.view.menu.MenuBuilder;

import com.limelight.menu.MenuPage;

/** Takes what an activity puts into a context menu, for the sheet to show in place of Android's popup. */
@SuppressLint("RestrictedApi") // Public, but the library's own: Android's ContextMenu can't be made by an app
public final class ActionMenu extends MenuBuilder implements ContextMenu {
    /** The group of the entries that end or remove something: the sheet draws them red. */
    public static final int RED = 1;

    interface Picked {
        void run(MenuItem item);
    }

    ActionMenu(Context context, ContextMenuInfo info) {
        super(context);
        setCurrentMenuInfo(info);
    }

    /** The entries as a page of the sheet, in the order the activity gave them. */
    MenuPage page(Picked picked) {
        MenuPage page = new MenuPage(null);
        for (MenuItem item : getVisibleItems()) {
            com.limelight.menu.MenuItem row = com.limelight.menu.MenuItem.action(0, String.valueOf(item.getTitle()),
                    () -> picked.run(item));
            row.red = item.getGroupId() == RED;
            if (item.isCheckable() && item.isChecked()) {
                row.value(() -> "✓");
            }
            page.add(row);
        }
        return page;
    }

    // The sheet has its own header
    @Override
    public ContextMenu setHeaderTitle(int title) {
        return this;
    }

    @Override
    public ContextMenu setHeaderTitle(CharSequence title) {
        return this;
    }

    @Override
    public ContextMenu setHeaderIcon(int icon) {
        return this;
    }

    @Override
    public ContextMenu setHeaderIcon(Drawable icon) {
        return this;
    }

    @Override
    public ContextMenu setHeaderView(View view) {
        return this;
    }
}
