package org.telegram.ui.ActionBar.theme;

import org.telegram.tlgen.*;

public interface ITheme {
    long getThemeId();

    TLGen_ThemeSettings getThemeSettings(int settingsIndex);
    TLGen_WallPaper getThemeWallPaper(int settingsIndex);
}
