using Toybox.Application as App;
using Toybox.Communications as Comm;
using Toybox.Graphics as Gfx;
using Toybox.System as Sys;
using Toybox.WatchUi as Ui;

class EdzesApp extends App.AppBase {
    function initialize() {
        AppBase.initialize();
    }

    function onStart(state) {
        Comm.registerForPhoneAppMessages(method(:onPhone));
    }

    // A telefon heti osszesitot kuld; eltaroljuk, hogy kesobb is latszodjon.
    function onPhone(msg) {
        var data = msg.data;
        setProperty("title", data["title"]);
        setProperty("count", data["count"]);
        setProperty("km", data["km"]);
        setProperty("time", data["time"]);
        setProperty("weeks", data["weeks"]);
        Ui.requestUpdate();
    }

    function getInitialView() {
        return [ new EdzesView() ];
    }
}

class EdzesView extends Ui.View {
    function initialize() {
        View.initialize();
    }

    // A telefon km-t kuld; az ora beallitasa szerint merfoldben is mutathato.
    hidden function distance(km) {
        if (Sys.getDeviceSettings().distanceUnits == Sys.UNIT_STATUTE) {
            return (km / 1.609344).format("%.1f") + " mi";
        }
        return km.format("%.1f") + " km";
    }

    function onUpdate(dc) {
        var app = App.getApp();
        var cx = dc.getWidth() / 2;
        var height = dc.getHeight();
        dc.setColor(Gfx.COLOR_WHITE, Gfx.COLOR_BLACK);
        dc.clear();

        var weeks = app.getProperty("weeks");
        if (weeks == null) {
            dc.drawText(cx, height / 2 - 20, Gfx.FONT_SMALL, "Send it from\nthe phone", Gfx.TEXT_JUSTIFY_CENTER);
            return;
        }

        var title = app.getProperty("title");
        if (title == null) {
            title = "This week";
        }
        dc.drawText(cx, 12, Gfx.FONT_XTINY, title, Gfx.TEXT_JUSTIFY_CENTER);
        dc.drawText(cx, 34, Gfx.FONT_LARGE, distance(app.getProperty("km")), Gfx.TEXT_JUSTIFY_CENTER);
        dc.drawText(cx, 70, Gfx.FONT_SMALL, app.getProperty("time") + "  /  " + app.getProperty("count") + " act.", Gfx.TEXT_JUSTIFY_CENTER);

        var max = 1;
        for (var i = 0; i < weeks.size(); i++) {
            if (weeks[i] > max) {
                max = weeks[i];
            }
        }
        var bottom = height - 35;
        var area = bottom - 110;
        var left = cx - weeks.size() * 9;
        for (var i = 0; i < weeks.size(); i++) {
            var bar = weeks[i] * area / max;
            dc.setColor(i == weeks.size() - 1 ? Gfx.COLOR_ORANGE : Gfx.COLOR_BLUE, Gfx.COLOR_TRANSPARENT);
            dc.fillRectangle(left + i * 18, bottom - bar, 14, bar);
        }
    }
}
