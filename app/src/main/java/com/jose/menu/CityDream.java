package com.jose.menu;

import android.service.dreams.DreamService;

/** El mismo protector de pantalla, como protector del sistema. */
public class CityDream extends DreamService {
    @Override
    public void onAttachedToWindow() {
        super.onAttachedToWindow();
        setInteractive(false);
        setFullscreen(true);
        setScreenBright(true);
        setContentView(new CityView(this));
    }
}
