package com.example.luminaryspace.ui;

import android.view.View;

public abstract class Screen {
    protected MainActivity act;
    View view;

    protected abstract View create();

    protected void onShow() {
    }

    protected void onHide() {
    }

    protected boolean onBack() {
        return false;
    }

    protected final View view() {
        if (view == null) view = create();
        return view;
    }

    protected final void rebuild() {
        view = null;
        if (act != null) act.refreshTop(this);
    }

    protected boolean tab() {
        return false;
    }
}
