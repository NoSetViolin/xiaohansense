/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.gui.widgets.input;

import meteordevelopment.meteorclient.gui.widgets.containers.WHorizontalList;

/** The same slider, text input and validation can also be laid out on two lines. */
public abstract class WNumberEdit extends WHorizontalList {
    protected WTextBox textBox;
    protected WSlider slider;
    private boolean stacked;

    public void stackSlider() {
        stacked = slider != null;
    }

    public boolean isStacked() {
        return stacked;
    }

    @Override
    protected void onCalculateSize() {
        if (!stacked) {
            super.onCalculateSize();
            return;
        }
        width = theme.scale(200);
        height = theme.scale(52);
    }

    @Override
    protected void onCalculateWidgetPositions() {
        if (!stacked) {
            super.onCalculateWidgetPositions();
            return;
        }
        textBox.width = theme.scale(68);
        textBox.x = x + width - textBox.width;
        textBox.y = y + theme.scale(14) - textBox.height / 2;
        slider.x = x;
        slider.y = y + theme.scale(42) - slider.height / 2;
        slider.width = width;
    }
}
