using Toybox.Application as App;
using Toybox.Graphics as Gfx;
using Toybox.WatchUi as Ui;

// Testsuly a teljesitmeny becslesehez.
class WeightView extends Ui.View {
    hidden var key;

    function initialize(name) {
        View.initialize();
        key = name;
    }

    function onUpdate(screen) {
        var dc = canvas(screen);
        var cx = dc.getWidth() / 2;
        dc.setColor(Gfx.COLOR_WHITE, Gfx.COLOR_BLACK);
        dc.clear();
        if (key.equals("capacity") || key.equals("charge")) {
            var size = key.equals("capacity");
            dc.drawText(cx, 40, Gfx.FONT_SMALL, size ? "E-bike battery" : "E-bike charge", Gfx.TEXT_JUSTIFY_CENTER);
            dc.drawText(cx, 80, Gfx.FONT_NUMBER_MEDIUM, App.getApp().setting(key, size ? 625 : 100).toString(), Gfx.TEXT_JUSTIFY_CENTER);
            dc.drawText(cx, 140, Gfx.FONT_XTINY, (size ? "Wh" : "%") + "   UP / DOWN", Gfx.TEXT_JUSTIFY_CENTER);
            return;
        }
        if (key.equals("restHeart") || key.equals("maxHeart")) {
            var rest = key.equals("restHeart");
            dc.drawText(cx, 40, Gfx.FONT_SMALL, rest ? "Rest HR" : "Max HR", Gfx.TEXT_JUSTIFY_CENTER);
            dc.drawText(cx, 80, Gfx.FONT_NUMBER_MEDIUM, App.getApp().setting(key, rest ? 60 : 190).toString(), Gfx.TEXT_JUSTIFY_CENTER);
            dc.drawText(cx, 140, Gfx.FONT_XTINY, "bpm   UP / DOWN", Gfx.TEXT_JUSTIFY_CENTER);
            return;
        }
        dc.drawText(cx, 40, Gfx.FONT_SMALL, key.equals("weight") ? "Weight" : App.getApp().bikeNames()[App.getApp().setting("bike", 0)], Gfx.TEXT_JUSTIFY_CENTER);
        dc.drawText(cx, 80, Gfx.FONT_NUMBER_MEDIUM, App.getApp().pounds() ? ((key.equals("weight") ? App.getApp().weight() : App.getApp().bikeWeight()) * 2.20462 + 0.5).toNumber().toString() : (key.equals("weight") ? App.getApp().weight() : App.getApp().bikeWeight()).toString(), Gfx.TEXT_JUSTIFY_CENTER);
        dc.drawText(cx, 140, Gfx.FONT_XTINY, (App.getApp().pounds() ? "lb" : "kg") + "   UP / DOWN", Gfx.TEXT_JUSTIFY_CENTER);
    }
}

class WeightDelegate extends Ui.BehaviorDelegate {
    hidden var key;

    function initialize(name) {
        BehaviorDelegate.initialize();
        key = name;
    }

    function onNextPage() {
        return change(-1);
    }

    function onPreviousPage() {
        return change(1);
    }

    // Vissza a My setup listara, ugyanarra a sorra.
    function onSelect() {
        Ui.popView(Ui.SLIDE_DOWN);
        return true;
    }

    hidden function change(step) {
        var app = App.getApp();
        if (key.equals("capacity")) {
            var value = app.setting(key, 625) + step * 25;
            app.setProperty(key, value < 200 ? 200 : (value > 1500 ? 1500 : value));
        } else if (key.equals("charge")) {
            var value = app.setting(key, 100) + step * 5;
            app.setProperty(key, value < 5 ? 5 : (value > 100 ? 100 : value));
        } else if (key.equals("restHeart")) {
            app.setProperty(key, app.setting(key, 60) + step);
        } else if (key.equals("maxHeart")) {
            app.setProperty(key, app.setting(key, 190) + step);
        } else if (key.equals("weight")) {
            app.setProperty("weight", app.weight() + step);
        } else {
            app.setProperty("bikeKg" + app.setting("bike", 0), app.bikeWeight() + step);
        }
        Ui.requestUpdate();
        return true;
    }
}
