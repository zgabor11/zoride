using Toybox.Time;
using Toybox.Activity;
using Toybox.Application as App;
using Toybox.Communications as Comm;
using Toybox.Graphics as Gfx;
using Toybox.Math;
using Toybox.System;
using Toybox.WatchUi as Ui;

class Sent extends Comm.ConnectionListener {
    function initialize() {
        ConnectionListener.initialize();
    }

    function onComplete() {
        App.getApp().pending = false;
        App.getApp().linked = true;
    }

    function onError() {
        App.getApp().pending = false;
        App.getApp().linked = false;
    }
}

class LiveView extends Ui.View {
    function initialize() {
        View.initialize();
    }

    function onUpdate(screen) {
        var dc = canvas(screen);
        var app = App.getApp();
        var data = app.values();
        var w = dc.getWidth();
        var h = dc.getHeight();
        var cx = w / 2;
        var background = app.light() ? Gfx.COLOR_WHITE : Gfx.COLOR_BLACK;
        dc.setColor(background, background);
        dc.clear();
        if (app.finish > 0) {
            finished(dc, app);
            return;
        }
        if (app.notice != null) {
            text(dc, cx, h / 2 - 14, Gfx.FONT_SMALL, ink(app), app.notice);
            return;
        }
        if (app.page > 0) {
            if (app.page == 1) {
                effort(dc, app, data);
            } else if (app.page == 2) {
                terrain(dc, app);
            } else if (app.page == 3) {
                laps(dc, app);
            } else if (app.page == 5) {
                motion(dc, app);
            } else if (app.page == 6) {
                reserves(dc, app);
            } else {
                map(dc, app, data);
            }
            return;
        }

        // Felso sav: az allapot szine. Az ido alatta, a hatteren, hogy jol latszodjon.
        var band = app.recording() ? Gfx.COLOR_DK_GREEN : (app.session == null ? Gfx.COLOR_DK_BLUE : Gfx.COLOR_DK_RED);
        dc.setColor(band, band);
        dc.fillRectangle(0, 0, w, 18);
        var names = [ "BIKE", "RUN", "WALK" ];
        var state = names[app.sport];
        if (app.autoPaused) {
            state = "AUTO PAUSE";
        } else if (app.session != null && !app.recording()) {
            state = "PAUSED";
        } else if (app.session == null && app.saved) {
            state = "SAVED";
        } else if (app.session == null && !app.gps) {
            state = names[app.sport] + "  GPS...";
        }
        text(dc, cx, 1, Gfx.FONT_XTINY, Gfx.COLOR_WHITE, state);
        var seconds = data["time"] == null || app.session == null ? 0 : data["time"] / 1000;
        var clock = (seconds / 3600).format("%d") + ":" + (seconds / 60 % 60).format("%02d") + ":" + (seconds % 60).format("%02d");
        big(dc, cx, 12, ink(app), clock, w, Gfx.FONT_MEDIUM);
        // Az ido ket oldalan az ora es a toltottseg.
        var now = System.getClockTime();
        text(dc, w * 22 / 100, 23, Gfx.FONT_XTINY, soft(app), now.hour.format("%d") + ":" + now.min.format("%02d"));
        text(dc, w * 78 / 100, 23, Gfx.FONT_XTINY, soft(app), System.getSystemStats().battery.format("%.0f") + "%");

        // Felso ket mezo.
        for (var i = 0; i < 2; i++) {
            var id = app.field(i);
            var x = w * (i == 0 ? 29 : 71) / 100;
            big(dc, x, 42, app.light() ? Gfx.COLOR_BLACK : color(app, id), value(app, data, id), w * 40 / 100,
                Gfx.FONT_LARGE);
            text(dc, x, 76, Gfx.FONT_XTINY, soft(app), label(id).toLower());
        }

        // A ket legnagyobb mezo. Vilagos hatteren a szam fekete, az olvashato a legjobban.
        line(dc, 47, w);
        line(dc, 96, w);
        for (var i = 0; i < 2; i++) {
            var id = app.field(2 + i);
            var x = i == 0 ? w / 4 + 2 : w * 3 / 4 - 2;
            text(dc, x, 97, Gfx.FONT_XTINY, color(app, id), label(id));
            if (id == 0 && app.lastUnit != null) {
                // Az utolso teljes kilometer atlaga a sebesseg mellett.
                var edge = i == 0 ? 22 : w - 22;
                text(dc, edge, 123, Gfx.FONT_XTINY, ink(app), app.speedText(app.lastUnit));
            }
            if (id == 2) {
                // Az atlagpulzus kicsiben a pulzus mellett, a kor szele fele.
                var average = Activity.getActivityInfo().averageHeartRate;
                if (average != null && app.session != null) {
                    var side = i == 0 ? 18 : w - 18;
                    text(dc, side, 123, Gfx.FONT_XTINY, ink(app), average.toString());
                }
            }
            var shift = id == 0 && app.lastUnit != null ? 10 : 0;
            var room = w / 2 - 6;
            if (shift != 0 && app.onFoot()) {
                // A tempo ("12:30") szeles: kisebb szam, hogy a kis km-atlag elferjen mellette.
                shift = 18;
                room = 64;
            }
            big(dc, x + (i == 0 ? shift : -shift), 112, app.light() ? Gfx.COLOR_BLACK : color(app, id), value(app, data, id), room, Gfx.FONT_NUMBER_MEDIUM);
        }
        dc.setColor(Gfx.COLOR_DK_GRAY, Gfx.COLOR_TRANSPARENT);
        dc.drawLine(cx, 100, cx, 156);
        line(dc, 159, w);

        // Also harom mezo.
        for (var i = 0; i < 3; i++) {
            var id = app.field(4 + i);
            cell(dc, w * (26 + i * 24) / 100, 159, label(id), value(app, data, id), color(app, id), soft(app));
        }

        // Telefonkapcsolat: zold vagy szurke pont.
        dc.setColor(app.linked ? Gfx.COLOR_GREEN : Gfx.COLOR_LT_GRAY, Gfx.COLOR_TRANSPARENT);
        dc.fillCircle(cx, h - 10, 4);
    }

    hidden function label(id) {
        // Tomb nelkul, mint a szineknel.
        var app = App.getApp();
        var foot = app.onFoot();
        if (id == 0) {
            return foot ? "min/" + app.distanceUnit() : app.speedUnit();
        } else if (id == 1) {
            return app.distanceUnit();
        } else if (id == 2) {
            return "bpm";
        } else if (id == 3) {
            return "AVG " + (foot ? "/" + app.distanceUnit() : app.speedUnit());
        } else if (id == 4) {
            return foot ? "STEPS" : "CAD";
        } else if (id == 5) {
            return "WATT";
        } else if (id == 6) {
            return "GRADE";
        } else if (id == 7) {
            return "ALT m";
        } else if (id == 8) {
            return "ASC m";
        } else if (id == 9) {
            return "KCAL";
        } else if (id == 10) {
            return foot ? "BEST /" + app.distanceUnit() : "MAX " + app.speedUnit();
        } else if (id == 11) {
            return "AVG HR";
        }
        return "CLOCK";
    }

    hidden function value(app, data, id) {
        var info = Activity.getActivityInfo();
        var running = app.session != null;
        if (id == 0) {
            return app.speedText(data["spd"]);
        } else if (id == 1) {
            return running ? number(data["dist"], 1 / app.unit(), "%.2f") : "0.00";
        } else if (id == 2) {
            return number(data["hr"], 1, "%d");
        } else if (id == 3) {
            return running ? app.speedText(data["avg"]) : "--";
        } else if (id == 4) {
            return number(app.onFoot() ? app.steps() : data["cad"], 1, "%d");
        } else if (id == 5) {
            return number(data["pow"], 1, "%d");
        } else if (id == 6) {
            return number(app.grade, 1, "%+.0f");
        } else if (id == 7) {
            return number(info.altitude, 1, "%.0f");
        } else if (id == 8) {
            return number(info.totalAscent, 1, "%.0f");
        } else if (id == 9) {
            return number(info.calories, 1, "%d");
        } else if (id == 10) {
            return app.speedText(app.topSpeed);
        } else if (id == 11) {
            return number(info.averageHeartRate, 1, "%d");
        }
        var now = System.getClockTime();
        return now.hour.format("%d") + ":" + now.min.format("%02d");
    }

    // Mezonkent allando szin: sotet hatteren elenk, vilagoson sotet arnyalat.
    hidden function color(app, id) {
        // Tombok nelkul: minden rajzolaskor lefut, es a foglalasba belefulladt az ora.
        var light = app.light();
        if (id == 0 || id == 9 || id == 10) {
            return light ? 0x005500 : 0x55FF55;
        } else if (id == 2 || id == 11) {
            return light ? 0xAA0000 : 0xFF5555;
        } else if (id == 5 || id == 8) {
            return light ? 0xAA5500 : 0xFFAA00;
        } else if (id == 1) {
            return light ? 0x000000 : 0xFFFF00;
        } else if (id == 3) {
            return light ? 0x0000AA : 0x00FFFF;
        } else if (id == 4) {
            return light ? 0x550055 : 0xFF55FF;
        } else if (id == 6) {
            return light ? 0x550000 : 0xFFAAAA;
        }
        return light ? 0x000000 : 0xFFFFFF;
    }

    hidden function tone(app, color) {
        if (!app.light()) {
            return color;
        }
        if (color == Gfx.COLOR_BLUE) {
            return Gfx.COLOR_DK_BLUE;
        }
        if (color == Gfx.COLOR_GREEN) {
            return Gfx.COLOR_DK_GREEN;
        }
        return color == Gfx.COLOR_YELLOW || color == Gfx.COLOR_ORANGE ? Gfx.COLOR_DK_RED : color;
    }

    // Szam nagy szambetuvel; betus ertek (pl. "NE", "DARK") a legnagyobb szovegbetuvel.
    hidden function figure(dc, x, y, color, value, room) {
        // Ugyanaz a szeles betu, mint a fo kepernyo felso mezoinel; a sor kozepere igazitva.
        var font = dc.getTextWidthInPixels(value, Gfx.FONT_LARGE) > room ? Gfx.FONT_MEDIUM : Gfx.FONT_LARGE;
        dc.setColor(color, Gfx.COLOR_TRANSPARENT);
        stroke(dc, x, y + 16, font, value, Gfx.TEXT_JUSTIFY_CENTER | Gfx.TEXT_JUSTIFY_VCENTER);
    }

    hidden function soft(app) {
        return app.light() ? Gfx.COLOR_DK_GRAY : Gfx.COLOR_LT_GRAY;
    }

    hidden function ink(app) {
        return app.light() ? Gfx.COLOR_BLACK : Gfx.COLOR_WHITE;
    }

    hidden function text(dc, x, y, font, color, value) {
        dc.setColor(color, Gfx.COLOR_TRANSPARENT);
        stroke(dc, x, y, font, value, Gfx.TEXT_JUSTIFY_CENTER);
    }

    // Vilagos hatteren a vekony betuk nehezen latszanak: egy pixellel eltolva ujra kirajzoljuk.
    hidden function stroke(dc, x, y, font, value, justify) {
        dc.drawText(x, y, font, value, justify);
        if (App.getApp().light()) {
            dc.drawText(x + 1, y, font, value, justify);
        }
    }

    // Also sor: nagy szam, alatta kisbetus felirat.
    hidden function cell(dc, x, y, label, value, color, soft) {
        var font = dc.getTextWidthInPixels(value, Gfx.FONT_LARGE) > 52 ? Gfx.FONT_MEDIUM : Gfx.FONT_LARGE;
        dc.setColor(color, Gfx.COLOR_TRANSPARENT);
        stroke(dc, x, y + 12, font, value, Gfx.TEXT_JUSTIFY_CENTER | Gfx.TEXT_JUSTIFY_VCENTER);
        text(dc, x, y + 22, Gfx.FONT_XTINY, soft, label.toLower());
    }

    // Az adott szambetu, ha elfer; kulonben a kovetkezo kisebb.
    hidden function big(dc, x, y, color, value, room, font) {
        if (value.equals("--")) {
            font = Gfx.FONT_LARGE;
        } else if (dc.getTextWidthInPixels(value, font) > room) {
            font = Gfx.FONT_NUMBER_MILD;
        }
        dc.setColor(color, Gfx.COLOR_TRANSPARENT);
        var justify = Gfx.TEXT_JUSTIFY_CENTER | Gfx.TEXT_JUSTIFY_VCENTER;
        stroke(dc, x, y + 20, font, value, justify);
        if (font == Gfx.FONT_NUMBER_MEDIUM) {
            // A sebesseg es a pulzus: egy-egy pixellel jobbra-balra is, hogy szelesebb legyen.
            stroke(dc, x - 1, y + 20, font, value, justify);
            stroke(dc, x + 1, y + 20, font, value, justify);
        }
    }

    hidden function line(dc, y, w) {
        dc.setColor(Gfx.COLOR_DK_GRAY, Gfx.COLOR_TRANSPARENT);
        dc.drawLine(10, y, w - 10, y);
    }

    hidden function number(value, factor, format) {
        return value == null ? "--" : (value * factor).format(format);
    }

    // Parokba rendezett adatok: cim, ertek, cim, ertek, majd a ket ertek szine.
    hidden function pairs(dc, app, rows, top, step) {
        var w = dc.getWidth();
        for (var r = 0; r < rows.size(); r++) {
            var y = top + r * step;
            if (r > 0) {
                line(dc, y - 1, w);
            }
            for (var i = 0; i < 2; i++) {
                var x = w * (i == 0 ? 30 : 70) / 100;
                text(dc, x, y, Gfx.FONT_XTINY, soft(app), rows[r][i * 2]);
                figure(dc, x, y + 14, tone(app, rows[r][4 + i]), rows[r][i * 2 + 1], w * 38 / 100);
            }
        }
    }

    // Kerekparnal: utes (a telefonrol) es gyorsulas / lassulas tablazatban, most es max.
    hidden function motion(dc, app) {
        var w = dc.getWidth();
        var now = app.shownAccel;
        var columns = [ w * 56 / 100, w * 80 / 100 ];
        text(dc, columns[0], 24, Gfx.FONT_XTINY, soft(app), "NOW");
        text(dc, columns[1], 24, Gfx.FONT_XTINY, soft(app), "MAX");
        var rows = [
            [ "ACCEL", (now > 0 ? now : 0.0).format("%.1f"), app.topAccel.format("%.1f") ],
            [ "BRAKE", (now < 0 ? -now : 0.0).format("%.1f"), app.topBrake.format("%.1f") ],
            [ "IMPACT G", app.shownImpact > 0 ? app.shownImpact.format("%.1f") : "--", app.topImpact > 0 ? app.topImpact.format("%.1f") : "--" ]
        ];
        for (var r = 0; r < rows.size(); r++) {
            var y = 50 + r * 44;
            line(dc, y - 2, w);
            var color = r == 2 && app.light() ? Gfx.COLOR_BLACK : tone(app, [ Gfx.COLOR_GREEN, Gfx.COLOR_ORANGE, Gfx.COLOR_YELLOW ][r]);
            text(dc, w * 22 / 100, y + 11, Gfx.FONT_XTINY, color, rows[r][0]);
            for (var i = 0; i < 2; i++) {
                figure(dc, columns[i], y + 2, color, rows[r][i + 1], w * 24 / 100);
            }
        }
        line(dc, 180, w);
        text(dc, w / 2, 184, Gfx.FONT_XTINY, soft(app), "m/s2");
    }

    // Tartalekok: e-bike akku es hatotav, hatralevo ut, napnyugta, ora toltottsege.
    hidden function reserves(dc, app) {
        var w = dc.getWidth();
        var info = Activity.getActivityInfo();
        var ebike = app.sport == 0 && app.setting("bike", 0) == 0;
        var dist = info.elapsedDistance;
        if (ebike) {
            var capacity = app.setting("capacity", 625);
            var rest = app.setting("charge", 100) * capacity / 100.0 - app.motorWh;
            rest = rest < 0 ? 0.0 : rest;
            var range = "--";
            if (dist != null && dist >= 2000 && app.motorWh >= 2) {
                var units = rest / app.motorWh * dist / app.unit();
                range = "~" + (units > 999 ? 999 : units).format("%.0f") + " " + app.distanceUnit();
            }
            text(dc, w / 2, 3, Gfx.FONT_XTINY, soft(app), "E-BIKE (est.)");
            text(dc, w * 33 / 100, 20, Gfx.FONT_MEDIUM, tone(app, Gfx.COLOR_GREEN), (rest * 100 / capacity).format("%.0f") + " %");
            text(dc, w * 68 / 100, 20, Gfx.FONT_MEDIUM, tone(app, Gfx.COLOR_BLUE), range);
            line(dc, 49, w);
        }

        var way = [ "TO START", "--", "DIRECTION", "--" ];
        if (app.plan != null) {
            var eta = "--";
            if (info.averageSpeed != null && info.averageSpeed > 0.5) {
                var when = System.getClockTime();
                var minutes = when.hour * 60 + when.min + (app.left / info.averageSpeed / 60).toNumber();
                eta = (minutes / 60 % 24).format("%d") + ":" + (minutes % 60).format("%02d");
            }
            way = [ "TO GO", (app.left / app.unit()).format("%.1f"), "ARRIVE", eta ];
        } else if (app.here != null && app.lats.size() > 0) {
            var x = (app.lons[0] / 100000.0 - app.here[1]) * 111320.0 * Math.cos(app.here[0] * Math.PI / 180);
            var y = (app.lats[0] / 100000.0 - app.here[0]) * 110540.0;
            way = [ "TO START", (Math.sqrt(x * x + y * y) / app.unit()).format("%.1f"), "DIRECTION", app.compass(x, y) ];
        }
        var rows = [
            [ way[0], way[1], way[2], way[3], Gfx.COLOR_BLUE, Gfx.COLOR_ORANGE ],
            [ "SUNSET", daylight(app), "WATCH %", System.getSystemStats().battery.format("%.0f"), Gfx.COLOR_YELLOW, Gfx.COLOR_GREEN ]
        ];
        pairs(dc, app, rows, ebike ? 50 : 36, ebike ? 49 : 55);

        line(dc, 149, w);
        var clock = System.getClockTime();
        text(dc, w / 2, 150, Gfx.FONT_NUMBER_MEDIUM, ink(app), clock.hour.format("%d") + ":" + clock.min.format("%02d"));
    }

    // Napnyugta helyi ido szerint (o:pp) a helybol es a datumbol; sotetben "DARK".
    hidden function daylight(app) {
        if (app.here == null) {
            return "--";
        }
        var now = Time.now().value();
        var day = now / 86400 - 10957;
        var lon = app.here[1];
        var rad = Math.PI / 180;
        var mean = 357.5291 + 0.98560028 * (day - lon / 360);
        mean = (mean - 360 * (mean / 360).toNumber()) * rad;
        var centre = 1.9148 * Math.sin(mean) + 0.02 * Math.sin(2 * mean);
        var ecliptic = mean + (centre + 282.9372) * rad;
        var transit = 0.0053 * Math.sin(mean) - 0.0069 * Math.sin(2 * ecliptic) - lon / 360;
        var sine = Math.sin(ecliptic) * 0.39779;
        var lat = app.here[0] * rad;
        var cosine = (-0.01454 - Math.sin(lat) * sine) / (Math.cos(lat) * Math.sqrt(1 - sine * sine));
        if (cosine < -1 || cosine > 1) {
            return "--";
        }
        var half = Math.acos(cosine) / (2 * Math.PI);
        var second = now % 86400;
        var sunset = (43200 + (transit + half) * 86400).toNumber();
        var sunrise = (43200 + (transit - half) * 86400).toNumber();
        // A napkelte vagy napnyugta atnyulhat az UTC ejfelen, ezert a napkeltetol eltelt idot nezzuk.
        var up = (second - sunrise + 172800) % 86400;
        if (up >= sunset - sunrise) {
            return "DARK";
        }
        var clock = System.getClockTime();
        var offset = clock.hour * 3600 + clock.min * 60 + clock.sec - second;
        var local = ((sunset + offset + 172800) % 86400) / 60;
        return (local / 60).format("%d") + ":" + (local % 60).format("%02d");
    }

    // Mentes utan: osszesito, majd a becsult pihenoido.
    hidden function finished(dc, app) {
        var w = dc.getWidth();
        var result = app.result;
        if (app.finish == 2) {
            text(dc, w / 2, 40, Gfx.FONT_SMALL, ink(app), "RECOVERY");
            text(dc, w / 2, 76, Gfx.FONT_NUMBER_MEDIUM, app.light() ? Gfx.COLOR_BLACK : Gfx.COLOR_GREEN, result["rest"].toString());
            text(dc, w / 2, 134, Gfx.FONT_SMALL, ink(app), "hours (estimate)");
            return;
        }
        var seconds = result["time"] == null ? 0 : result["time"] / 1000;
        var time = (seconds / 3600).format("%d") + ":" + (seconds / 60 % 60).format("%02d") + ":" + (seconds % 60).format("%02d");
        text(dc, w / 2, 6, Gfx.FONT_XTINY, Gfx.COLOR_GREEN, "SAVED");
        var rows = [
            [ "TIME", time, app.distanceUnit(), number(result["dist"], 1 / app.unit(), "%.2f"), Gfx.COLOR_GREEN, Gfx.COLOR_ORANGE ],
            [ "AVG", app.speedText(result["avg"]), "MAX", app.speedText(result["max"]), Gfx.COLOR_BLUE, Gfx.COLOR_BLUE ],
            [ "AVG HR", number(result["hr"], 1, "%d"), "MAX HR", number(result["maxHr"], 1, "%d"), Gfx.COLOR_RED, Gfx.COLOR_RED ],
            [ "ASCENT", number(result["up"], 1, "%.0f"), "KCAL", number(result["kcal"], 1, "%d"), Gfx.COLOR_ORANGE, Gfx.COLOR_PINK ]
        ];
        pairs(dc, app, rows, 22, 43);
        if (app.topImpact > 0) {
            text(dc, w / 2, 196, Gfx.FONT_XTINY, soft(app), "MAX " + app.topImpact.format("%.1f") + " G");
        }
    }

    // Most / atlag / max: sebesseg, pulzus, watt.
    hidden function effort(dc, app, data) {
        var info = Activity.getActivityInfo();
        var w = dc.getWidth();
        var columns = [ w * 21 / 100, w / 2, w * 79 / 100 ];
        var heads = [ "NOW", "AVG", "MAX" ];
        for (var i = 0; i < 3; i++) {
            // A felso sorban szukebb a kor: a fejlec beljebb kerul.
            text(dc, w * (30 + i * 20) / 100, 14, Gfx.FONT_XTINY, soft(app), heads[i]);
        }
        var average = app.averagePower();
        var rows = [
            [ app.onFoot() ? "min/" + app.distanceUnit() : app.speedUnit(), app.speedText(data["spd"]), app.speedText(info.averageSpeed), app.speedText(app.topSpeed), Gfx.COLOR_BLUE ],
            [ "bpm", number(data["hr"], 1, "%d"), number(info.averageHeartRate, 1, "%d"), number(info.maxHeartRate, 1, "%d"), app.light() ? Gfx.COLOR_RED : 0xFF5555 ],
            [ "WATT", number(data["pow"], 1, "%d"), number(average, 1, "%d"), number(app.maxPower, 1, "%d"), Gfx.COLOR_ORANGE ],
            [ "VO2max", number(app.vo2Now, 1, "%.0f"), number(app.vo2, 1, "%.0f"), number(app.vo2Top, 1, "%.0f"), Gfx.COLOR_GREEN ]
        ];
        for (var r = 0; r < rows.size(); r++) {
            var y = 33 + r * 42;
            line(dc, y - 1, w);
            text(dc, w / 2, y, Gfx.FONT_XTINY, tone(app, rows[r][4]), rows[r][0]);
            for (var i = 0; i < 3; i++) {
                // Ha nem fer el az oszlopban, kisebb betu, hogy ne logjon a szomszedba.
                figure(dc, r == 3 ? w * (28 + i * 22) / 100 : columns[i], y + 11, app.light() ? Gfx.COLOR_BLACK : (i == 0 ? rows[r][4] : ink(app)), rows[r][i + 1], w * 27 / 100);
            }
        }
    }

    // Magassag es emelkedes parokban.
    hidden function terrain(dc, app) {
        var info = Activity.getActivityInfo();
        var w = dc.getWidth();
        var descent = info has :totalDescent ? info.totalDescent : null;
        var rows = [
            [ "ALT m", number(info.altitude, 1, "%.0f"), "MAX ALT", number(app.maxAltitude, 1, "%.0f"), Gfx.COLOR_GREEN, Gfx.COLOR_GREEN ],
            [ "ASCENT", number(info.totalAscent, 1, "%.0f"), "DESCENT", number(descent, 1, "%.0f"), Gfx.COLOR_ORANGE, Gfx.COLOR_BLUE ],
            null,
            [ "TEMP C", number(app.temperature, 1, "%.0f"), "KCAL", number(info.calories, 1, "%d"), Gfx.COLOR_BLUE, Gfx.COLOR_PINK ]
        ];
        for (var r = 0; r < rows.size(); r++) {
            var y = 19 + r * 46;
            if (r > 0) {
                line(dc, y - 1, w);
            }
            if (rows[r] == null) {
                // Max lejto - mostani - max emelkedo egymas mellett.
                var heads = [ "MAX DN", "GRADE %", "MAX UP" ];
                var values = [ number(app.maxDown, -1, "%.0f"), number(app.grade, 1, "%+.0f"), number(app.maxUp, 1, "%.0f") ];
                for (var i = 0; i < 3; i++) {
                    var x = w * (22 + i * 28) / 100;
                    text(dc, x, y, Gfx.FONT_XTINY, i == 1 ? Gfx.COLOR_ORANGE : soft(app), heads[i]);
                    figure(dc, x, y + 14, tone(app, [ Gfx.COLOR_BLUE, Gfx.COLOR_ORANGE, Gfx.COLOR_RED ][i]), values[i], w * 26 / 100);
                }
                continue;
            }
            for (var i = 0; i < 2; i++) {
                var x = w * (i == 0 ? (r == 3 ? 33 : 30) : (r == 3 ? 67 : 70)) / 100;
                text(dc, x, y, Gfx.FONT_XTINY, soft(app), rows[r][i * 2]);
                figure(dc, x, y + 14, tone(app, rows[r][4 + i]), rows[r][i * 2 + 1], w * 38 / 100);
            }
        }
    }

    hidden function laps(dc, app) {
        var w = dc.getWidth();
        var km = app.distanceUnit();
        text(dc, w / 2, 8, Gfx.FONT_XTINY, soft(app), app.manual ? "LAPS" : (app.miles() ? "MILE LAPS" : "KM LAPS"));
        var heads = [ "#", km, "time", "watt" ];
        for (var i = 0; i < 4; i++) {
            text(dc, [ 34, 76, 128, 170 ][i], 30, Gfx.FONT_XTINY, soft(app), heads[i]);
        }
        var rows = [];
        if (app.session != null) {
            var lap = app.current();
            rows.add([ ">", lap[0], null, lap[1] ]);
        }
        for (var i = app.splits.size() - 1; i >= 0 && rows.size() < 5; i--) {
            rows.add(app.splits[i]);
        }
        for (var i = 0; i < rows.size(); i++) {
            var split = rows[i];
            var y = 50 + i * 29;
            text(dc, 34, y, Gfx.FONT_MEDIUM, soft(app), split[0].toString());
            text(dc, 76, y, Gfx.FONT_MEDIUM, tone(app, Gfx.COLOR_BLUE), (split[3] / app.unit()).format("%.2f"));
            text(dc, 128, y, Gfx.FONT_MEDIUM, tone(app, Gfx.COLOR_GREEN), app.minutes(split[1]));
            text(dc, 172, y, Gfx.FONT_MEDIUM, tone(app, Gfx.COLOR_ORANGE), split[2] == null ? "--" : split[2].toString());
        }
        text(dc, w / 2, 196, Gfx.FONT_XTINY, soft(app), "BACK = lap");
    }

    // Megtett utvonal (eszak felul) es a legfontosabb adatok. Terkephatter ezen az oran nincs.
    hidden function map(dc, app, data) {
        var w = dc.getWidth();
        var h = dc.getHeight();
        var count = app.lats.size();
        var plan = app.plan;
        if (count < 2 && plan == null) {
            text(dc, w / 2, h / 2 - 12, Gfx.FONT_SMALL, ink(app), "Route: waiting");
        } else {
            var minLat = plan == null ? app.lats[0] / 100000.0 : app.degree(0);
            var maxLat = minLat;
            var minLon = plan == null ? app.lons[0] / 100000.0 : app.degree(1);
            var maxLon = minLon;
            var planned = plan == null ? 0 : plan.size() / 2;
            var total = count + planned + (app.here == null ? 0 : 1);
            for (var i = 0; i < total; i++) {
                var lat = i < count ? app.lats[i] / 100000.0 : (i < count + planned ? app.degree((i - count) * 2) : app.here[0]);
                var lon = i < count ? app.lons[i] / 100000.0 : (i < count + planned ? app.degree((i - count) * 2 + 1) : app.here[1]);
                minLat = lat < minLat ? lat : minLat;
                maxLat = lat > maxLat ? lat : maxLat;
                minLon = lon < minLon ? lon : minLon;
                maxLon = lon > maxLon ? lon : maxLon;
            }
            var squeeze = Math.cos(minLat * Math.PI / 180);
            var tall = maxLat - minLat;
            var wide = (maxLon - minLon) * squeeze;
            var span = tall > wide ? tall : wide;
            if (span < 0.001) {
                span = 0.001;
            }
            var scale = 116 / span;
            var x = null;
            var y = null;
            if (dc has :setPenWidth) {
                dc.setPenWidth(5);
            }
            dc.setColor(Gfx.COLOR_PINK, Gfx.COLOR_TRANSPARENT);
            for (var i = 0; i < planned; i++) {
                var nextX = w / 2 + ((app.degree(i * 2 + 1) - minLon) * squeeze - wide / 2) * scale;
                var nextY = h / 2 - ((app.degree(i * 2) - minLat) - tall / 2) * scale;
                if (x != null) {
                    dc.drawLine(x, y, nextX, nextY);
                }
                x = nextX;
                y = nextY;
            }
            x = null;
            if (dc has :setPenWidth) {
                dc.setPenWidth(3);
            }
            dc.setColor(Gfx.COLOR_BLUE, Gfx.COLOR_TRANSPARENT);
            for (var i = 0; i < count; i++) {
                var nextX = w / 2 + ((app.lons[i] / 100000.0 - minLon) * squeeze - wide / 2) * scale;
                var nextY = h / 2 - ((app.lats[i] / 100000.0 - minLat) - tall / 2) * scale;
                if (x != null) {
                    dc.drawLine(x, y, nextX, nextY);
                }
                x = nextX;
                y = nextY;
            }
            if (dc has :setPenWidth) {
                dc.setPenWidth(1);
            }
            var lat = app.here != null ? app.here[0] : (count > 0 ? app.lats[count - 1] / 100000.0 : null);
            var lon = app.here != null ? app.here[1] : (count > 0 ? app.lons[count - 1] / 100000.0 : null);
            if (lat != null) {
                dc.setColor(Gfx.COLOR_GREEN, Gfx.COLOR_TRANSPARENT);
                dc.fillCircle(w / 2 + ((lon - minLon) * squeeze - wide / 2) * scale,
                    h / 2 - ((lat - minLat) - tall / 2) * scale, 5);
            }
        }
        var speed = app.speedText(data["spd"]) + (app.onFoot() ? " /" + app.distanceUnit() : " " + app.speedUnit());
        var pulse = number(data["hr"], 1, "%d") + " bpm";
        var km = number(data["dist"], 1 / app.unit(), "%.2f") + " " + app.distanceUnit();
        text(dc, w / 2, 6, Gfx.FONT_MEDIUM, color(app, 0), speed);
        if (plan == null) {
            text(dc, w / 2, h - 56, Gfx.FONT_MEDIUM, color(app, 2), pulse);
        } else if (app.off != null && (!app.joined || app.lost)) {
            var far = app.off < (app.miles() ? 160 : 1000) ? app.off.format("%d") + " m " : (app.off / app.unit()).format("%.1f") + " " + app.distanceUnit() + " ";
            text(dc, w / 2, h - 56, Gfx.FONT_MEDIUM, Gfx.COLOR_ORANGE, far + app.toward);
        } else {
            text(dc, w / 2, h - 56, Gfx.FONT_MEDIUM, Gfx.COLOR_PINK, (app.left / app.unit()).format("%.1f") + " " + app.distanceUnit() + " left");
        }
        text(dc, w / 2, h - 30, Gfx.FONT_SMALL, color(app, 1), km);
    }
}
