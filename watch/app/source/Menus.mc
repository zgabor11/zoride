using Toybox.Activity;
using Toybox.Application as App;
using Toybox.Attention;
using Toybox.Graphics as Gfx;
using Toybox.Math;
using Toybox.WatchUi as Ui;

function showPauseMenu() {
    showList(3, Ui.SLIDE_UP);
}

function showList(kind, slide) {
    var view = new SetupView(kind);
    Ui.pushView(view, new SetupDelegate(view), slide);
}

function showSettings() {
    showList(0, Ui.SLIDE_UP);
}

// Sajat lista a rendszer menuje helyett: az sok memoriat foglal, es rogzites kozben elszallt tole az app.
// kind: 0 beallitasok, 1 sajat adatok, 2 a fo kepernyo mezoi, 3 szunet, 4 elvetes megerositese.
class SetupView extends Ui.View {
    var at = 0;
    var kind;

    function initialize(which) {
        View.initialize();
        kind = which;
    }

    function rows() {
        if (kind == 4) {
            return [ :no, :yes ];
        }
        if (kind == 2) {
            return [ 0, 1, 2, 3, 4, 5, 6 ];
        }
        var app = App.getApp();
        if (kind == 3) {
            // Elol a harom lezaro pont egyutt; az elvetes kulon kepernyon ker megerositest.
            var pause = [ :resume, :save, :discard ];
            if (app.here != null && app.lats.size() > 0) {
                pause.add(:home);
            }
            pause.add(:settings);
            return pause;
        }
        var ebike = app.sport == 0 && app.setting("bike", 0) == 0;
        var rows = [];
        if (kind == 0) {
            // Elol, ami menet kozben valtozik.
            if (ebike) {
                rows.add(:assist);
            }
            if (app.sport == 0) {
                rows.add(:surface);
            }
            rows.add(:fields);
            rows.add(:autopause);
            rows.add(:backlight);
            rows.add(:theme);
            if (app.plan != null) {
                rows.add(:noRoute);
            }
            rows.add(:setup);
            return rows;
        }
        if (app.sport == 0) {
            rows.add(:bike);
            rows.add(:bikeWeight);
            if (ebike) {
                rows.add(:limit);
                rows.add(:capacity);
                rows.add(:charge);
            }
        }
        rows.add(:weight);
        rows.add(:restHeart);
        rows.add(:maxHeart);
        return rows;
    }

    hidden function label(item) {
        var app = App.getApp();
        if (kind == 2) {
            var places = [ "TL", "TR", "Big L", "Big R", "Low L", "Low M", "Low R" ];
            var names = [ "Speed", "Distance", "Heart", "Avg speed", "Cadence", "Watt", "Grade",
                "Altitude", "Ascent", "Calories", "Max speed", "Avg HR", "Clock" ];
            return places[item] + ": " + names[app.field(item)];
        }
        if (item == :resume) {
            return "Resume";
        } else if (item == :save) {
            return "Save";
        } else if (item == :discard) {
            return "Discard";
        } else if (item == :no) {
            return "No, keep it";
        } else if (item == :yes) {
            return "Yes, discard";
        } else if (item == :settings) {
            return "Settings >";
        } else if (item == :home) {
            // Legvonalban a rajthoz: tavolsag es irany.
            var x = (app.lons[0] / 100000.0 - app.here[1]) * 111320.0 * Math.cos(app.here[0] * Math.PI / 180);
            var y = (app.lats[0] / 100000.0 - app.here[0]) * 110540.0;
            return "Start: " + (Math.sqrt(x * x + y * y) / app.unit()).format("%.1f") + " " + app.distanceUnit() + " " + app.compass(x, y);
        } else if (item == :assist) {
            return "Assist: " + app.assistNames()[app.setting("assist", 3)];
        } else if (item == :surface) {
            return "Surface: " + [ "road", "gravel", "trail", "mud" ][app.setting("surface", 2)];
        } else if (item == :fields) {
            return [ "Bike", "Run", "Walk" ][app.sport] + " fields >";
        } else if (item == :autopause) {
            var limit = app.setting("autopause", 0);
            return limit == 0 ? "Pause: off" : "Pause: " + (app.miles() ? (limit / 1.609344).format("%.1f") : limit) + " " + app.speedUnit();
        } else if (item == :backlight) {
            return app.setting("backlight", 0) == 1 ? "Light: always" : "Light: button";
        } else if (item == :theme) {
            return app.light() ? "Theme: light" : "Theme: dark";
        } else if (item == :noRoute) {
            return "Remove route";
        } else if (item == :setup) {
            return "My setup >";
        } else if (item == :bike) {
            return "Bike: " + app.bikeNames()[app.setting("bike", 0)];
        } else if (item == :bikeWeight) {
            return "Bike wt: " + app.mass(app.bikeWeight());
        } else if (item == :limit) {
            return app.setting("limit", 1) == 1 ? "Limit: 25 km/h" : "Limit: none";
        } else if (item == :capacity) {
            return "Battery: " + app.setting("capacity", 625) + " Wh";
        } else if (item == :charge) {
            return "Charge: " + app.setting("charge", 100) + " %";
        } else if (item == :weight) {
            return "Weight: " + app.mass(app.weight());
        } else if (item == :restHeart) {
            return "Rest HR: " + app.setting("restHeart", 60);
        }
        return "Max HR: " + app.setting("maxHeart", 190);
    }

    function onUpdate(screen) {
        var dc = canvas(screen);
        var cx = dc.getWidth() / 2;
        dc.setColor(Gfx.COLOR_WHITE, Gfx.COLOR_BLACK);
        dc.clear();
        dc.drawText(cx, kind == 3 ? 6 : 10, Gfx.FONT_XTINY, [ "SETTINGS", "MY SETUP", "FIELDS", "PAUSED", "DISCARD?" ][kind], Gfx.TEXT_JUSTIFY_CENTER);
        if (kind == 3) {
            // Az eddigi ido es tav a lista felett.
            var app = App.getApp();
            var info = Activity.getActivityInfo();
            var seconds = info == null || info.timerTime == null ? 0 : info.timerTime / 1000;
            var far = info == null || info.elapsedDistance == null ? 0.0 : info.elapsedDistance;
            dc.drawText(cx, 27, Gfx.FONT_SMALL, (seconds / 3600).format("%d") + ":" + (seconds / 60 % 60).format("%02d") + ":" + (seconds % 60).format("%02d")
                + "  " + (far / app.unit()).format("%.1f") + " " + app.distanceUnit(), Gfx.TEXT_JUSTIFY_CENTER);
            // Atlagsebesseg (gyalog tempo) es atlagpulzus.
            var heart = info == null || info.averageHeartRate == null ? "--" : info.averageHeartRate.format("%d");
            dc.drawText(cx, 51, Gfx.FONT_SMALL, app.speedText(info == null ? null : info.averageSpeed) + " "
                + (app.onFoot() ? "/" + app.distanceUnit() : app.speedUnit()) + "  " + heart + " bpm", Gfx.TEXT_JUSTIFY_CENTER);
        }
        var list = rows();
        var count = list.size();
        if (kind == 4) {
            // Ket valasz, korbeforgas nelkul.
            for (var i = 0; i < count; i++) {
                dc.setColor(i == at ? Gfx.COLOR_YELLOW : Gfx.COLOR_LT_GRAY, Gfx.COLOR_TRANSPARENT);
                dc.drawText(cx, 80 + i * 44, Gfx.FONT_MEDIUM, label(list[i]), Gfx.TEXT_JUSTIFY_CENTER);
            }
            return;
        }
        for (var j = kind == 3 ? -1 : -2; j <= 2; j++) {
            dc.setColor(j == 0 ? Gfx.COLOR_YELLOW : Gfx.COLOR_LT_GRAY, Gfx.COLOR_TRANSPARENT);
            dc.drawText(cx, kind == 3 ? 112 + j * 30 : 94 + j * 34, j == 0 ? Gfx.FONT_MEDIUM : Gfx.FONT_SMALL, label(list[(at + j + count) % count]), Gfx.TEXT_JUSTIFY_CENTER);
        }
    }
}

class SetupDelegate extends Ui.BehaviorDelegate {
    hidden var view;

    function initialize(setup) {
        BehaviorDelegate.initialize();
        view = setup;
    }

    function onNextPage() {
        return move(1);
    }

    function onPreviousPage() {
        return move(-1);
    }

    hidden function move(step) {
        var count = view.rows().size();
        view.at = (view.at + step + count) % count;
        Ui.requestUpdate();
        return true;
    }

    hidden function cycle(key, standard, count) {
        var app = App.getApp();
        app.setProperty(key, (app.setting(key, standard) + 1) % count);
    }

    // START: a kijelolt sor erteke lep egyet, a lista a helyen marad.
    function onSelect() {
        var app = App.getApp();
        var item = view.rows()[view.at];
        if (view.kind == 4) {
            if (item == :yes) {
                Ui.popView(Ui.SLIDE_DOWN);
                app.discard();
            } else {
                var pause = new SetupView(3);
                Ui.switchToView(pause, new SetupDelegate(pause), Ui.SLIDE_RIGHT);
            }
        } else if (view.kind == 3) {
            if (item == :settings) {
                showSettings();
                return true;
            }
            if (item == :discard) {
                var ask = new SetupView(4);
                Ui.switchToView(ask, new SetupDelegate(ask), Ui.SLIDE_LEFT);
                return true;
            }
            // Elobb a lista zarul be, utana a muvelet, ahogy a rendszer menujenel is.
            Ui.popView(Ui.SLIDE_DOWN);
            if (item == :resume) {
                app.start();
            } else if (item == :save) {
                app.save();
            } else {
                app.page = 6;
            }
        } else if (view.kind == 2) {
            app.setProperty("f2_" + item + "_" + app.sport, (app.field(item) + 1) % 13);
        } else if (item == :assist) {
            cycle("assist", 3, 5);
        } else if (item == :surface) {
            cycle("surface", 2, 4);
        } else if (item == :fields) {
            showList(2, Ui.SLIDE_LEFT);
        } else if (item == :autopause) {
            var limit = app.setting("autopause", 0);
            app.setProperty("autopause", limit == 0 ? 3 : (limit >= 5 ? 0 : limit + 1));
        } else if (item == :backlight) {
            var on = app.setting("backlight", 0) == 1;
            app.setProperty("backlight", on ? 0 : 1);
            if (on && Attention has :backlight) {
                Attention.backlight(false);
            }
        } else if (item == :theme) {
            app.setProperty("light", !app.light());
        } else if (item == :noRoute) {
            app.deleteProperty("route");
            app.deleteProperty("routeAt");
            app.setPlan(null, null);
            view.at = 0;
        } else if (item == :setup) {
            showList(1, Ui.SLIDE_LEFT);
        } else if (item == :bike) {
            cycle("bike", 0, 4);
        } else if (item == :limit) {
            app.setProperty("limit", app.setting("limit", 1) == 1 ? 0 : 1);
        } else {
            var key = item == :bikeWeight ? "bike" : (item == :capacity ? "capacity" : (item == :charge ? "charge"
                : (item == :weight ? "weight" : (item == :restHeart ? "restHeart" : "maxHeart"))));
            Ui.pushView(new WeightView(key), new WeightDelegate(key), Ui.SLIDE_UP);
        }
        Ui.requestUpdate();
        return true;
    }
}
