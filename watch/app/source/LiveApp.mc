using Toybox.Time;
using Toybox.Activity;
using Toybox.ActivityRecording as Recording;
using Toybox.Application as App;
using Toybox.Attention;
using Toybox.Communications as Comm;
using Toybox.FitContributor as Fit;
using Toybox.Graphics as Gfx;
using Toybox.Math;
using Toybox.Position;
using Toybox.Sensor;
using Toybox.System;
using Toybox.Timer;
using Toybox.WatchUi as Ui;

using Toybox.ActivityMonitor as Monitor;

// Sajat aktivitas-app: az ora rogziti a FIT fajlt, kozben a telefonnak is kuldi az adatokat.
class LiveApp extends App.AppBase {
    var session = null;
    var sport = 0;
    var timer = null;
    var ticks = 0;
    var pending = false;
    var linked = false;
    var heart = null;
    hidden var sentAt = 0;
    var cadence = null;
    var autoPaused = false;
    hidden var slow = 0;
    hidden var fast = 0;
    // Lejto (%) es becsult teljesitmeny (W), masodpercenkent frissul.
    var grade = null;
    var power = null;
    var saved = false;
    // Lapozas, utvonal (tizedfok) es az utolso km-korok [sorszam, mp, watt].
    var page = 0;
    // A megtett utvonal fokok szazezredeben: a tizedes tort pontonkent ket objektum, betelne toluk a memoria.
    var lats = [];
    var lons = [];
    var splits = [];
    var gps = false;
    hidden var exitIn = 0;
    // Mentes utan: 1 osszesito, 2 pihenoido; a [result] a lezart edzes szamai.
    var finish = 0;
    var result = null;
    // A mozgas lapjahoz: az utolso es a legnagyobb ertekek.
    var shownImpact = 0.0;
    var shownAccel = 0.0;
    var topImpact = 0.0;
    var topAccel = 0.0;
    var topBrake = 0.0;
    // kcal egy km-re (vagy merfoldre): az utolso kb. 500 meteren, es a legnagyobb.
    var burnNow = null;
    var burnMax = null;
    hidden var burnSamples = [];
    hidden var lapCount = 0;
    hidden var lapStart = 0;
    hidden var lapMeters = 0.0;
    // Az utolso teljes kilometer (merfold) atlagsebessege m/s-ban.
    var lastUnit = null;
    hidden var units = 0;
    hidden var unitStart = 0;
    // Az elso BACK gombnyomas utan csak kezi korok vannak.
    var manual = false;
    hidden var lapPower = 0.0;
    hidden var lapSamples = 0;
    hidden var baseDistance = null;
    hidden var baseAltitude = null;
    hidden var powerSum = 0.0;
    hidden var powerCount = 0;
    hidden var powerField = null;
    hidden var gradeField = null;
    hidden var averageField = null;
    hidden var vo2Field = null;
    hidden var vo2Series = null;
    hidden var fitnessField = null;
    hidden var wattsSmooth = 0.0;
    hidden var beatsSmooth = 0.0;
    hidden var runningField = null;
    // Kb. 30 masodperces simitott watt ("a Power").
    hidden var smooth = null;
    hidden var vamField = null;
    // Utes (G) a kormanyra rogzitett telefonrol; az ora csak beirja az aktivitasba.
    hidden var impactField = null;
    hidden var maxImpactField = null;
    hidden var impact = 0.0;
    hidden var maxImpact = 0.0;
    // Gyorsulas (m/s2, lassitasnal negativ), az ora sajat sebessegebol.
    hidden var accelField = null;
    // Energia kcal/km-ben: gorbe, atlag es legnagyobb.
    hidden var energyField = null;
    hidden var avgEnergyField = null;
    hidden var maxEnergyField = null;
    hidden var maxAccelField = null;
    hidden var maxBrakeField = null;
    hidden var lastSpeed = null;
    hidden var lastSpeedAt = 0;
    hidden var maxAccel = 0.0;
    hidden var maxBrake = 0.0;
    var vo2 = null;
    // A telefonrol kapott utvonal: [szelesseg, hosszusag, ...], es ahol jarunk rajta.
    var plan = null;
    var here = null;
    var joined = false;
    var lost = false;
    var off = null;
    var toward = "";
    // Rovid uzenet a kijelzon (pl. megerkezett az utvonal): szoveg es hatralevo masodperc.
    var notice = null;
    hidden var noticeLeft = 0;
    var maxPower = null;
    var maxAltitude = null;
    var maxUp = null;
    var maxDown = null;
    hidden var startSteps = 0;
    var temperature = null;
    // A motor eddig felhasznalt energiaja (Wh, becsles) es a mostani teljesitmenye.
    var motorWh = 0.0;
    hidden var motorNow = 0.0;
    var left = 0.0;
    var heading = 1;
    hidden var planMeters = [];
    hidden var away = null;
    hidden var planLoop = false;
    hidden var position = 0.0;
    hidden var travelled = 0.0;
    hidden var backwards = 0.0;
    hidden var alerted = -60;

    function initialize() {
        AppBase.initialize();
    }

    function onStart(state) {
        Position.enableLocationEvents(Position.LOCATION_CONTINUOUS, method(:onPosition));
        // Minden parositott szenzort be kell kapcsolni, kulonben a cadence 0 marad.
        Sensor.setEnabledSensors([Sensor.SENSOR_HEARTRATE, Sensor.SENSOR_BIKESPEED, Sensor.SENSOR_BIKECADENCE,
            Sensor.SENSOR_BIKEPOWER, Sensor.SENSOR_FOOTPOD, Sensor.SENSOR_TEMPERATURE]);
        // Feliratkozas nelkul a csuklos pulzusmero nem ad erteket.
        Sensor.enableSensorEvents(method(:onSensor));
        // A regi, suru utvonaltol inditaskor betelt a memoria: a telefon mar ritkabbat kuld.
        var route = getProperty("route");
        if (route != null && route.size() > 60) {
            deleteProperty("route");
            deleteProperty("routeAt");
            route = null;
            notice = "Resend route";
            noticeLeft = 10;
        }
        setPlan(route, getProperty("routeAt"));
        if (Comm has :registerForPhoneAppMessages) {
            Comm.registerForPhoneAppMessages(method(:onPhone));
        }
        timer = new Timer.Timer();
        timer.start(method(:onTick), 1000, true);
    }

    function onStop(state) {
        // Kilepeskor a felbehagyott aktivitas se vesszen el.
        save();
        timer.stop();
        Sensor.enableSensorEvents(null);
        Position.enableLocationEvents(Position.LOCATION_DISABLE, method(:onPosition));
    }

    function onPosition(info) {
        gps = info.accuracy != null && info.accuracy >= Position.QUALITY_USABLE;
        if (gps && info.position != null) {
            here = info.position.toDegrees();
        }
    }

    function onPhone(message) {
        var data = message.data;
        if (data instanceof Toybox.Lang.Dictionary && (data.hasKey("g"))) {
            // Ket rekord kozott a legnagyobb marad meg.
            if (recording()) {
                if (data["g"] > impact) {
                    impact = data["g"].toFloat();
                }
            }
            return;
        }
        if (data instanceof Toybox.Lang.Dictionary && data.hasKey("route")) {
            var at = data.hasKey("at") ? data["at"] : null;
            // A setPlan helyben egesz szamokka alakit, igy a mentett peldany sem foglal objektumokat.
            setPlan(data["route"], at);
            setProperty("route", data["route"]);
            setProperty("routeAt", at);
            notice = plan == null ? "Route removed" : "New route " + (planMeters[planMeters.size() - 1] / unit()).format("%.1f") + " " + distanceUnit();
            noticeLeft = 5;
            buzz();
            Ui.requestUpdate();
        }
    }

    // Uj (vagy torolt: null) utvonal; a kovetes elorol kezdodik.
    function setPlan(points, at) {
        // A regi utvonal memoriaja felszabadul, mielott az uj felepul.
        plan = null;
        planMeters = null;
        joined = false;
        lost = false;
        off = null;
        heading = 1;
        position = 0.0;
        travelled = 0.0;
        backwards = 0.0;
        if (points == null || points.size() < 4) {
            return;
        }
        // Fokok szazezrede es egesz meterek: az egesz szam nem foglal objektumot.
        for (var i = 0; i < points.size(); i++) {
            if (!(points[i] instanceof Toybox.Lang.Number)) {
                points[i] = (points[i] * 100000).toNumber();
            }
        }
        plan = points;
        // A telefon az eredeti vonal mentett meterszamait is kuldi: az egyszerusites nem rovidit.
        if (at != null && at.size() == plan.size() / 2) {
            for (var i = 0; i < at.size(); i++) {
                at[i] = at[i].toNumber();
            }
            planMeters = at;
        } else {
            planMeters = [ 0 ];
            var sum = 0.0;
            for (var i = 2; i < plan.size(); i += 2) {
                var x = east(degree(i - 1), degree(i + 1), degree(i - 2));
                var y = north(degree(i - 2), degree(i));
                sum += Math.sqrt(x * x + y * y);
                planMeters.add(sum.toNumber());
            }
        }
        var last = plan.size() - 2;
        var dx = east(degree(1), degree(last + 1), degree(0));
        var dy = north(degree(0), degree(last));
        planLoop = Math.sqrt(dx * dx + dy * dy) < 100;
        away = new [planMeters.size() - 1];
        left = planMeters[planMeters.size() - 1];
    }

    hidden function east(from, to, lat) {
        return (to - from) * 111320.0 * Math.cos(lat * Math.PI / 180);
    }

    hidden function north(from, to) {
        return (to - from) * 110540.0;
    }

    function degree(index) {
        return plan[index] / 100000.0;
    }

    // Hol vagyunk a vonalhoz kepest (ugyanaz a logika, mint a telefonon).
    hidden function follow() {
        if (plan == null || here == null) {
            return;
        }
        var count = planMeters.size() - 1;
        // Csak egesz szamokat tarol: a tizedes tort objektum, abbol a fenix 3 keveset bir.
        // A vonal pontjai meterben, a sajat helyunkhoz kepest; egyszer szamoljuk, es nem
        // hivunk fuggvenyt szakaszonkent, kulonben a futasido-orzo leallitja az appot.
        var lat = (here[0] * 100000).toNumber();
        var lon = (here[1] * 100000).toNumber();
        var wide = 1.1132 * Math.cos(here[0] * Math.PI / 180);
        var ax = (plan[1] - lon) * wide;
        var ay = (plan[0] - lat) * 1.1054;
        var bx; var by; var dx; var dy; var square; var t; var x; var y; var far;
        var best = 2000000000;
        for (var i = 0; i < count; i++) {
            bx = (plan[i * 2 + 3] - lon) * wide;
            by = (plan[i * 2 + 2] - lat) * 1.1054;
            dx = bx - ax;
            dy = by - ay;
            square = dx * dx + dy * dy;
            t = square == 0 ? 0.0 : -(ax * dx + ay * dy) / square;
            t = t < 0 ? 0.0 : (t > 1 ? 1.0 : t);
            x = ax + t * dx;
            y = ay + t * dy;
            far = Math.sqrt(x * x + y * y).toNumber();
            away[i] = far;
            if (far < best) {
                best = far;
            }
            ax = bx;
            ay = by;
        }
        var score = null;
        var nearest = 0;
        var closeX = 0.0;
        var closeY = 0.0;
        var at = 0.0;
        var along; var step = 0.0; var value;
        for (var i = 0; i < count; i++) {
            if (away[i] > best + 15) {
                continue;
            }
            ax = (plan[i * 2 + 1] - lon) * wide;
            ay = (plan[i * 2] - lat) * 1.1054;
            dx = (plan[i * 2 + 3] - lon) * wide - ax;
            dy = (plan[i * 2 + 2] - lat) * 1.1054 - ay;
            square = dx * dx + dy * dy;
            t = square == 0 ? 0.0 : -(ax * dx + ay * dy) / square;
            t = t < 0 ? 0.0 : (t > 1 ? 1.0 : t);
            along = planMeters[i] + t * (planMeters[i + 1] - planMeters[i]);
            step = (along - position) * heading;
            value = step >= -30 ? step : 1000 - step * 3;
            if (score == null || value < score) {
                score = value;
                nearest = away[i];
                closeX = ax + t * dx;
                closeY = ay + t * dy;
                at = along;
            }
        }
        off = nearest;
        toward = compass(closeX, closeY);
        var length = planMeters[count];
        if (off <= 25) {
            lost = false;
            if (!joined) {
                joined = true;
            } else {
                step = at - position;
                if (planLoop && step < -length / 2) {
                    step += length;
                } else if (planLoop && step > length / 2) {
                    step -= length;
                }
                travelled += step * heading;
                backwards += step * heading;
                if (backwards > 0) {
                    backwards = 0.0;
                }
                if (backwards < -150) {
                    heading = -heading;
                    travelled = -travelled;
                    backwards = 0.0;
                }
            }
        } else if (joined && off > 45) {
            lost = true;
        }
        if (off <= 40) {
            position = at;
        }
        if (!joined) {
            left = length;
        } else if (planLoop) {
            left = travelled < -30 ? -travelled : length - travelled;
        } else {
            left = heading > 0 ? length - position : position;
        }
        if (left < 0) {
            left = 0.0;
        }
        if (lost && recording() && ticks - alerted >= 60) {
            alerted = ticks;
            if (Attention has :vibrate) {
                var on = new Attention.VibeProfile(100, 400);
                var pause = new Attention.VibeProfile(0, 200);
                Attention.vibrate([ on, pause, on, pause, on ]);
            }
        }
    }

    // Gyalog (futas, seta) tempo es lepes kell, nem km/h es cadence.
    function onFoot() {
        return sport != 0;
    }

    // A mertekegyseg az ora rendszerbeallitasat koveti.
    function miles() {
        return System.getDeviceSettings().distanceUnits == System.UNIT_STATUTE;
    }

    function pounds() {
        return System.getDeviceSettings().weightUnits == System.UNIT_STATUTE;
    }

    function unit() {
        return miles() ? 1609.344 : 1000.0;
    }

    function distanceUnit() {
        return miles() ? "mi" : "km";
    }

    function speedUnit() {
        return miles() ? "mph" : "km/h";
    }

    function mass(kg) {
        return pounds() ? (kg * 2.20462 + 0.5).toNumber() + " lb" : kg + " kg";
    }

    hidden function dailySteps() {
        var info = Monitor.getInfo();
        return info == null || info.steps == null ? 0 : info.steps;
    }

    // Az aktivitas lepesei; ejfelkor az ora napi szamlaloja nullazodik.
    function steps() {
        if (session == null) {
            return null;
        }
        var value = dailySteps() - startSteps;
        return value < 0 ? dailySteps() : value;
    }

    // m/s -> "5:00" perc/km, vagy km/h.
    function speedText(speed) {
        if (speed == null) {
            return "--";
        }
        if (!onFoot()) {
            return (speed * 3600 / unit()).format("%.1f");
        }
        if (speed < 0.3) {
            return "--";
        }
        var seconds = (unit() / speed + 0.5).toNumber();
        return (seconds / 60).format("%d") + ":" + (seconds % 60).format("%02d");
    }

    function averagePower() {
        return powerCount == 0 ? null : powerSum / powerCount;
    }

    function compass(x, y) {
        var names = [ "N", "NE", "E", "SE", "S", "SW", "W", "NW" ];
        var ns = y > 0 ? 0 : 4;
        var ax = x.abs();
        var ay = y.abs();
        if (ax < ay * 0.414) {
            return names[ns];
        }
        if (ay < ax * 0.414) {
            return names[x > 0 ? 2 : 6];
        }
        return names[y > 0 ? (x > 0 ? 1 : 7) : (x > 0 ? 3 : 5)];
    }

    function onSensor(info) {
        heart = info.heartRate;
        cadence = info.cadence;
        if (info has :temperature) {
            temperature = info.temperature;
        }
    }

    function getInitialView() {
        return [ new LiveView(), new LiveDelegate() ];
    }

    function weight() {
        var value = getProperty("weight");
        return value == null ? 75 : value;
    }

    // A pulzustartalek kihasznalt hanyada a beallitott nyugalmi es max pulzusbol.
    function heartReserve(rate) {
        var rest = setting("restHeart", 60);
        var range = setting("maxHeart", 190) - rest;
        return (rate - rest) / (range < 1 ? 1.0 : range.toFloat());
    }

    function assistNames() {
        return [ "off", "eco", "tour", "emtb", "turbo" ];
    }

    // E-bike-on a kerekpares resze; ugyanaz a szamitas, mint a telefonon.
    function riderPower(need, speed) {
        motorNow = 0.0;
        if (need <= 0) {
            return 0.0;
        }
        var mode = setting("assist", 3);
        var kmh = speed * 3.6;
        var help = setting("limit", 1) == 1 ? (27 - kmh) / 2.0 : 1.0;
        help = mode == 0 || help < 0 ? 0.0 : (help > 1 ? 1.0 : help);
        var total = need + (8 + 0.6 * kmh) * (1 - help);
        var peak = mode == 1 ? 150 : (mode == 2 ? 300 : 600);
        var low = 0.0;
        var high = total.toFloat();
        for (var i = 0; i < 14; i++) {
            var rider = (low + high) / 2;
            var support = mode == 0 ? 0.0 : (mode == 1 ? 0.5 : (mode == 2 ? 1.2 : 3.0));
            if (mode == 3) {
                var part = (rider - 50) / 150.0;
                support = 1.2 + 1.8 * (part < 0 ? 0.0 : (part > 1 ? 1.0 : part));
            }
            var motor = support * rider;
            motor = (motor > peak ? peak : motor) * help;
            if (rider + motor < total) {
                low = rider;
            } else {
                high = rider;
            }
        }
        motorNow = total - high;
        return high;
    }

    function recording() {
        return session != null && session.isRecording();
    }

    function buzz() {
        if (Attention has :vibrate) {
            Attention.vibrate([ new Attention.VibeProfile(75, 200) ]);
        }
    }

    function start() {
        if (session == null) {
            var kinds = [ Recording.SPORT_CYCLING, Recording.SPORT_RUNNING, Recording.SPORT_WALKING ];
            var names = [ "Cycling", "Running", "Walking" ];
            session = Recording.createSession({ :name => names[sport], :sport => kinds[sport] });
            powerField = session.createField("Est Power", 0, Fit.DATA_TYPE_UINT16,
                { :mesgType => Fit.MESG_TYPE_RECORD, :units => "W", :nativeNum => 7 });
            gradeField = session.createField("Grade", 1, Fit.DATA_TYPE_FLOAT,
                { :mesgType => Fit.MESG_TYPE_RECORD, :units => "%" });
            averageField = session.createField("Avg Est Power", 2, Fit.DATA_TYPE_UINT16,
                { :mesgType => Fit.MESG_TYPE_SESSION, :units => "W", :nativeNum => 20 });
            vo2Series = session.createField("VO2max", 14, Fit.DATA_TYPE_FLOAT,
                { :mesgType => Fit.MESG_TYPE_RECORD, :units => "ml/kg/min" });
            fitnessField = session.createField("Fitness", 15, Fit.DATA_TYPE_FLOAT,
                { :mesgType => Fit.MESG_TYPE_RECORD, :units => "W/bpm" });
            wattsSmooth = 0.0;
            beatsSmooth = 0.0;
            vo2Field = session.createField("Est VO2max", 3, Fit.DATA_TYPE_FLOAT,
                { :mesgType => Fit.MESG_TYPE_SESSION, :units => "ml/kg/min" });
            runningField = session.createField("a Power", 4, Fit.DATA_TYPE_UINT16,
                { :mesgType => Fit.MESG_TYPE_RECORD, :units => "W" });
            vamField = session.createField("VAM", 5, Fit.DATA_TYPE_SINT16,
                { :mesgType => Fit.MESG_TYPE_RECORD, :units => "m/h" });
            // A Connectben mindig kcal/km, mert azt nem szamolja at.
            energyField = session.createField("Energy", 11, Fit.DATA_TYPE_FLOAT,
                { :mesgType => Fit.MESG_TYPE_RECORD, :units => "kcal/km" });
            avgEnergyField = session.createField("Avg Energy", 12, Fit.DATA_TYPE_FLOAT,
                { :mesgType => Fit.MESG_TYPE_SESSION, :units => "kcal/km" });
            maxEnergyField = session.createField("Max Energy", 13, Fit.DATA_TYPE_FLOAT,
                { :mesgType => Fit.MESG_TYPE_SESSION, :units => "kcal/km" });
            // Csak kerekparnal merunk utest.
            impactField = null;
            maxImpactField = null;
            accelField = null;
            maxAccelField = null;
            maxBrakeField = null;
            if (sport == 0) {
                accelField = session.createField("Acceleration", 8, Fit.DATA_TYPE_FLOAT,
                    { :mesgType => Fit.MESG_TYPE_RECORD, :units => "m/s2" });
                maxAccelField = session.createField("Max Acceleration", 9, Fit.DATA_TYPE_FLOAT,
                    { :mesgType => Fit.MESG_TYPE_SESSION, :units => "m/s2" });
                maxBrakeField = session.createField("Max Braking", 10, Fit.DATA_TYPE_FLOAT,
                    { :mesgType => Fit.MESG_TYPE_SESSION, :units => "m/s2" });
            }
            impact = 0.0;
            maxImpact = 0.0;
            lastSpeed = null;
            maxAccel = 0.0;
            maxBrake = 0.0;
            vo2 = null;
            smooth = null;
            powerSum = 0.0;
            powerCount = 0;
            motorWh = 0.0;
            saved = false;
            maxPower = null;
            vo2Now = null;
            vo2Top = null;
            topSpeed = null;
            priorSpeed = 0.0;
            maxAltitude = null;
            maxUp = null;
            maxDown = null;
            startSteps = dailySteps();
            page = 0;
            lats = [];
            lons = [];
            splits = [];
            lapCount = 0;
            lapStart = 0;
            lapMeters = 0.0;
            manual = false;
            lastUnit = null;
            units = 0;
            unitStart = 0;
            lapPower = 0.0;
            lapSamples = 0;
            shownImpact = 0.0;
            shownAccel = 0.0;
            topImpact = 0.0;
            topAccel = 0.0;
            topBrake = 0.0;
            burnNow = null;
            burnMax = null;
            burnSamples = [];
        }
        session.start();
        autoPaused = false;
        slow = 0;
        buzz();
        send();
        Ui.requestUpdate();
    }

    function pause() {
        autoPaused = false;
        if (recording()) {
            session.stop();
            buzz();
            send();
        }
        Ui.requestUpdate();
    }

    function lap() {
        var info = Activity.getActivityInfo();
        if (recording() && info.timerTime != null) {
            if (!manual) {
                manual = true;
                splits = [];
                lapCount = 0;
            }
            cut(info);
            var split = splits[splits.size() - 1];
            notice = "Lap " + split[0] + "  " + minutes(split[1]);
            noticeLeft = 3;
            Ui.requestUpdate();
        }
    }

    function minutes(seconds) {
        return (seconds / 60).format("%d") + ":" + (seconds % 60).format("%02d");
    }

    // A futo kor ideje masodpercben es hossza meterben.
    function current() {
        var info = Activity.getActivityInfo();
        var time = info.timerTime == null ? 0 : (info.timerTime - lapStart) / 1000;
        var meters = info.elapsedDistance == null ? 0.0 : info.elapsedDistance - lapMeters;
        return [ time, meters ];
    }

    // Lezarja a futo kort, es ujat kezd.
    hidden function cut(info) {
        var lap = current();
        lapCount++;
        var watts = lapSamples == 0 ? null : (lapPower / lapSamples).toNumber();
        splits.add([ lapCount, lap[0], watts, lap[1] ]);
        if (splits.size() > 5) {
            splits = splits.slice(1, null);
        }
        lapStart = info.timerTime;
        lapMeters += lap[1];
        lapPower = 0.0;
        lapSamples = 0;
        session.addLap();
        buzz();
    }

    function save() {
        if (session == null) {
            return;
        }
        if (session.isRecording()) {
            session.stop();
        }
        var info = Activity.getActivityInfo();
        result = {
            "time" => info.timerTime, "dist" => info.elapsedDistance, "avg" => info.averageSpeed, "max" => topSpeed,
            "hr" => info.averageHeartRate, "maxHr" => info.maxHeartRate, "up" => info.totalAscent, "kcal" => info.calories,
            "rest" => recovery(info)
        };
        session.save();
        clear();
        saved = true;
        finish = 1;
        exitIn = 6;
        buzz();
    }

    function discard() {
        if (session != null) {
            if (session.isRecording()) {
                session.stop();
            }
            session.discard();
            clear();
            // Elvetes utan nincs mit mutatni, az app bezarul.
            System.exit();
        }
    }

    hidden function clear() {
        session = null;
        page = 0;
        autoPaused = false;
        powerField = null;
        gradeField = null;
        averageField = null;
        vo2Field = null;
        fitnessField = null;
        runningField = null;
        vamField = null;
        baseDistance = null;
        baseAltitude = null;
        grade = null;
        power = null;
        Ui.requestUpdate();
    }

    function onTick() {
        ticks++;
        // A rendszer par masodperc utan lekapcsolja, ezert ujra es ujra kerni kell.
        if (setting("backlight", 0) == 1 && Attention has :backlight) {
            try {
                Attention.backlight(true);
            } catch (e) {
            }
        }
        if (exitIn > 0) {
            exitIn--;
            if (exitIn == 0) {
                advance();
            }
        }
        if (noticeLeft > 0) {
            noticeLeft--;
            if (noticeLeft == 0) {
                notice = null;
            }
        }
        autoPause();
        measure();
        var activity = Activity.getActivityInfo();
        if (activity != null) {
            // Ha a szenzoresemeny nem ad pulzust, az aktivitas adataibol vesszuk.
            if (heart == null) {
                heart = activity.currentHeartRate;
            }
            burn(activity);
        }
        follow();
        // Ritkabban kuldunk, hogy a Bluetooth es az akku birja.
        if (ticks % 3 == 0) {
            send();
        }
        Ui.requestUpdate();
    }

    // A beallitott sebesseg alatt 4 mp utan szunet, felette 2 mp utan folytatas.
    hidden function autoPause() {
        var limit = setting("autopause", 0);
        if (limit == 0 || session == null || !(recording() || autoPaused)) {
            return;
        }
        var info = Activity.getActivityInfo();
        if (!gps || info == null || info.currentSpeed == null) {
            return;
        }
        var speed = info.currentSpeed * 3.6;
        slow = speed < limit ? slow + 1 : 0;
        fast = speed > limit + 0.5 ? fast + 1 : 0;
        if (recording() && slow >= 4) {
            session.stop();
            autoPaused = true;
            fast = 0;
            buzz();
        } else if (autoPaused && fast >= 2) {
            session.start();
            autoPaused = false;
            slow = 0;
            buzz();
        }
    }

    function setting(key, standard) {
        var value = getProperty(key);
        return value == null ? standard : value;
    }

    function light() {
        return setting("light", false);
    }

    // A fo kepernyo het helye: melyik mezo (lasd LiveView.label) latszik ott.
    // Sportonkent kulon; amig egy sporthoz nincs sajat, a regi kozos beallitas el.
    function field(slot) {
        // Fent atlag es tav, nagyban a mostani sebesseg es pulzus.
        return setting("f2_" + slot + "_" + sport, [ 3, 1, 0, 2, 4, 5, 6 ][slot]);
    }

    function bikeNames() {
        return [ "E-MTB", "MTB", "Gravel", "Road" ];
    }

    function bikeWeight() {
        var bike = setting("bike", 0);
        var standard = bike == 0 ? setting("bikeWeight", 24) : [ 24, 14, 11, 9 ][bike];
        return setting("bikeKg" + bike, standard);
    }

    // Energiafelhasznalas tavolsagegysegenkent, az ora kaloriaszamlalojabol.
    hidden function burn(info) {
        if (!recording() || info.elapsedDistance == null || info.calories == null) {
            return;
        }
        var distance = info.elapsedDistance;
        if (distance >= 200) {
            avgEnergyField.setData(info.calories * 1000.0 / distance);
        }
        // Az elso 400 meterig 0 a gorben.
        energyField.setData(burnNow == null ? 0.0 : burnNow * 1000.0 / unit());
        if (burnMax != null) {
            maxEnergyField.setData(burnMax * 1000.0 / unit());
        }
        if (burnSamples.size() == 0 || distance - burnSamples[burnSamples.size() - 1][0] >= 100) {
            burnSamples.add([ distance, info.calories ]);
            if (burnSamples.size() > 6) {
                burnSamples = burnSamples.slice(1, null);
            }
            var length = distance - burnSamples[0][0];
            if (length >= 400) {
                burnNow = (info.calories - burnSamples[0][1]) * unit() / length;
                if (burnMax == null || burnNow > burnMax) {
                    burnMax = burnNow;
                }
            }
        }
    }

    // Pihenoido becslese (ora) az idobol es az atlagpulzusbol; nem a Garmin sajat szamitasa.
    hidden function recovery(info) {
        var effort = 0.5;
        if (info.averageHeartRate != null) {
            effort = heartReserve(info.averageHeartRate);
            effort = effort < 0 ? 0.0 : (effort > 1 ? 1.0 : effort);
        }
        var time = info.timerTime == null ? 0 : info.timerTime;
        var hours = (time / 3600000.0 * effort * effort * 100 * 0.5 + 0.5).toNumber();
        return hours < 1 ? 1 : (hours > 72 ? 72 : hours);
    }

    // Az osszesito utan pihenoido, aztan bezarul az app; gombnyomassal is lehet leptetni.
    function advance() {
        if (finish == 1) {
            finish = 2;
            exitIn = 4;
            Ui.requestUpdate();
        } else {
            System.exit();
        }
    }

    hidden function measure() {
        var info = Activity.getActivityInfo();
        if (info == null) {
            return;
        }
        var distance = info.elapsedDistance;
        var altitude = info.altitude;
        if (distance != null && altitude != null) {
            if (baseDistance == null) {
                baseDistance = distance;
                baseAltitude = altitude;
            } else if (distance - baseDistance >= 30) {
                // Legalabb 30 meteres szakaszon, kulonben a magassag zaja eluralkodik.
                var value = (altitude - baseAltitude) * 100.0 / (distance - baseDistance);
                grade = value > 45 ? 45.0 : (value < -45 ? -45.0 : value);
                baseDistance = distance;
                baseAltitude = altitude;
            }
        }
        var speed = info.currentSpeed;
        power = null;
        if (sport == 0 && info.currentPower != null) {
            // Parositott teljesitmenymero eseten a mert ertek.
            power = info.currentPower;
        } else if (speed != null && sport == 0) {
            var slope = grade == null ? 0.0 : grade / 100.0;
            var rolling = [ 0.008, 0.015, 0.025, 0.045 ][setting("surface", 2)];
            var force = (weight() + bikeWeight()) * 9.81 * (rolling + slope) + 0.3 * speed * speed;
            var need = speed < 0.5 || force < 0 ? 0.0 : force * speed / 0.95;
            if (setting("bike", 0) == 0) {
                need = riderPower(need, speed);
            }
            power = need.toNumber();
            // Masodpercenkent hivjuk; a motor es az elektronika hatasfoka kb. 75%.
            if (setting("bike", 0) == 0 && recording()) {
                motorWh += motorNow / 0.75 / 3600.0;
            }
        } else if (speed != null && sport == 1) {
            // A beragadt vagy ugro GPS-sebesseg ne adjon tobb szaz wattot.
            power = (1.04 * weight() * (speed > 7 ? 7.0 : speed)).toNumber();
        } else if (speed != null && sport == 2) {
            power = (0.52 * weight() * (speed > 3 ? 3.0 : speed)).toNumber();
        }
        // Gyalog lepes nelkul nincs watt: ulve egy GPS-ugras sem adhat csucserteket.
        if (sport != 0) {
            var walked = dailySteps();
            stillFor = walked == lastSteps ? stillFor + 1 : 0;
            lastSteps = walked;
            var step = info.currentCadence != null ? info.currentCadence : cadence;
            if (power != null && (step == null || step == 0) && stillFor >= 10) {
                power = 0;
            }
        }
        if (recording() && speed != null) {
            var steady = speed < priorSpeed ? speed : priorSpeed;
            if (topSpeed == null || steady > topSpeed) {
                topSpeed = steady;
            }
            priorSpeed = speed;
        }
        if (recording()) {
            // Az utesmezot csak akkor vesszuk fel, ha a telefon tenyleg kuld adatot.
            if (sport == 0 && impactField == null && impact > 0) {
                impactField = session.createField("Impact", 6, Fit.DATA_TYPE_FLOAT,
                    { :mesgType => Fit.MESG_TYPE_RECORD, :units => "G" });
                maxImpactField = session.createField("Max Impact", 7, Fit.DATA_TYPE_FLOAT,
                    { :mesgType => Fit.MESG_TYPE_SESSION, :units => "G" });
            }
            if (impactField != null) {
                // 0 = nem jott adat a telefonrol.
                impactField.setData(impact);
                shownImpact = impact;
                if (impact > topImpact) {
                    topImpact = impact;
                }
                if (impact > maxImpact) {
                    maxImpact = impact;
                    maxImpactField.setData(maxImpact);
                }
                impact = 0.0;
            }
            if (accelField != null) {
                // Ket meres kulonbsege, simitas nelkul; szunet vagy kimaradas utan 0.
                var accel = 0.0;
                var at = System.getTimer();
                if (speed != null && lastSpeed != null) {
                    var seconds = (at - lastSpeedAt) / 1000.0;
                    if (seconds > 0.5 && seconds <= 5) {
                        accel = (speed - lastSpeed) / seconds;
                    }
                }
                lastSpeed = speed;
                lastSpeedAt = at;
                accelField.setData(accel);
                shownAccel = accel;
                if (accel > topAccel) {
                    topAccel = accel;
                }
                if (-accel > topBrake) {
                    topBrake = -accel;
                }
                if (accel > maxAccel) {
                    maxAccel = accel;
                    maxAccelField.setData(maxAccel);
                }
                // A legnagyobb lassulas pozitiv szamkent.
                if (-accel > maxBrake) {
                    maxBrake = -accel;
                    maxBrakeField.setData(maxBrake);
                }
            }
            if (power != null) {
                powerSum += power;
                powerCount++;
                powerField.setData(power > 65000 ? 65000 : power);
                averageField.setData((powerSum / powerCount).toNumber());
                smooth = smooth == null ? power.toFloat() : smooth + (power - smooth) / 30.0;
                runningField.setData(smooth.toNumber());
                // Fittseg: watt / szivveres, kb. 60 mp-es simitassal; mint a telefonon.
                if (heart != null && heart > 69 && power > 0) {
                    wattsSmooth = beatsSmooth == 0.0 ? power.toFloat() : wattsSmooth + (power - wattsSmooth) / 60.0;
                    beatsSmooth = beatsSmooth == 0.0 ? heart.toFloat() : beatsSmooth + (heart - beatsSmooth) / 60.0;
                    fitnessField.setData(wattsSmooth / beatsSmooth);
                }
            }
            if (grade != null) {
                gradeField.setData(grade);
                // Fuggoleges sebesseg (m/h) a lejtobol es a sebessegbol; lejtmenetben negativ.
                if (speed != null) {
                    vamField.setData((speed * grade * 36).toNumber());
                }
            }
            if (power != null) {
                lapPower += power;
                lapSamples++;
            }
            if (power != null && (maxPower == null || power > maxPower)) {
                maxPower = power;
            }
            if (info.altitude != null && (maxAltitude == null || info.altitude > maxAltitude)) {
                maxAltitude = info.altitude;
            }
            if (grade != null) {
                if (grade > 0 && (maxUp == null || grade > maxUp)) {
                    maxUp = grade;
                }
                if (grade < 0 && (maxDown == null || grade < maxDown)) {
                    maxDown = grade;
                }
            }
            estimate(info);
            momentary(info);
            track(info);
            autoLap(info);
            if (info.elapsedDistance != null && info.timerTime != null && info.elapsedDistance >= (units + 1) * unit()) {
                units++;
                if (info.timerTime > unitStart) {
                    lastUnit = unit() * 1000.0 / (info.timerTime - unitStart);
                }
                unitStart = info.timerTime;
            }
        }
    }

    // A pillanatnyi (kisimitott) es a legnagyobb becsles a mostani pulzusbol es teljesitmenybol.
    var vo2Now = null;
    var vo2Top = null;
    // Legnagyobb sebesseg ket egymast koveto meresbol, hogy egy GPS-ugras ne szamitson.
    var topSpeed = null;
    hidden var priorSpeed = 0.0;
    // Lepesszamlalo, ha az ora nem ad utemet.
    hidden var lastSteps = 0;
    hidden var stillFor = 100;

    hidden function momentary(info) {
        if (heart == null || info.timerTime == null || info.timerTime < 60000 || info.currentSpeed == null) {
            return;
        }
        var reserve = heartReserve(heart);
        if (reserve < 0.4 || reserve > 1.0) {
            return;
        }
        var oxygen = 3.5 + (sport == 2 ? 0.1 : 0.2) * info.currentSpeed * 60;
        if (sport == 0) {
            if (power == null || power == 0) {
                return;
            }
            oxygen = 7 + 10.8 * power / weight();
        }
        var value = 3.5 + (oxygen - 3.5) / reserve;
        if (value >= 15 && value <= 85) {
            vo2Now = vo2Now == null ? value : vo2Now * 0.95 + value * 0.05;
            if (info.timerTime >= 120000 && (vo2Top == null || vo2Now > vo2Top)) {
                vo2Top = vo2Now;
            }
        }
    }

    // VO2max becslese az atlagokbol (ACSM, a beallitott nyugalmi es max pulzussal), 6 perc utan.
    hidden function estimate(info) {
        if (info.timerTime == null || info.timerTime < 360000 || info.averageHeartRate == null || info.elapsedDistance == null) {
            return;
        }
        var reserve = heartReserve(info.averageHeartRate);
        if (reserve < 0.4 || reserve > 1.0) {
            return;
        }
        var perMinute = info.elapsedDistance / (info.timerTime / 1000.0) * 60;
        var oxygen = 3.5 + (sport == 2 ? 0.1 : 0.2) * perMinute;
        if (sport == 0) {
            if (powerCount == 0) {
                return;
            }
            oxygen = 7 + 10.8 * (powerSum / powerCount) / weight();
        }
        var value = 3.5 + (oxygen - 3.5) / reserve;
        if (value >= 15 && value <= 85) {
            vo2 = value;
            vo2Field.setData(value);
            vo2Series.setData(value);
        }
    }

    // Utvonalpont kb. 10 meterenkent; ha sok, minden masodikat eldobja.
    hidden function track(info) {
        if (info.currentLocation == null) {
            return;
        }
        var at = info.currentLocation.toDegrees();
        var lat = (at[0] * 100000).toNumber();
        var lon = (at[1] * 100000).toNumber();
        var last = lats.size() - 1;
        if (last >= 0 && (lat - lats[last]).abs() < 9 && (lon - lons[last]).abs() < 13) {
            return;
        }
        lats.add(lat);
        lons.add(lon);
        if (lats.size() > 120) {
            var a = [];
            var b = [];
            for (var i = 0; i < lats.size(); i += 2) {
                a.add(lats[i]);
                b.add(lons[i]);
            }
            lats = a;
            lons = b;
        }
    }

    // Kilometerenkent uj kor, igy a Garmin Connect is mutatja a reszidoket.
    hidden function autoLap(info) {
        if (!manual && info.elapsedDistance != null && info.timerTime != null && info.elapsedDistance >= (lapCount + 1) * unit()) {
            cut(info);
        }
    }

    function values() {
        var data = { "rec" => recording() ? 1 : 0, "sport" => sport };
        var info = Activity.getActivityInfo();
        if (info != null) {
            put(data, "hr", info.currentHeartRate);
            put(data, "spd", info.currentSpeed);
            put(data, "avg", info.averageSpeed);
            put(data, "dist", info.elapsedDistance);
            put(data, "time", info.timerTime);
            put(data, "cad", info.currentCadence);
            put(data, "alt", info.altitude);
            put(data, "asc", info.totalAscent);
            put(data, "kcal", info.calories);
            if (info.currentLocation != null) {
                var degrees = info.currentLocation.toDegrees();
                data["lat"] = degrees[0];
                data["lon"] = degrees[1];
            }
        }
        put(data, "pow", power);
        put(data, "temp", temperature);
        put(data, "steps", steps());
        if (data["hr"] == null) {
            put(data, "hr", heart);
        }
        if (cadence != null && (data["cad"] == null || data["cad"] == 0)) {
            data["cad"] = cadence;
        }
        return data;
    }

    hidden function put(data, key, value) {
        if (value != null) {
            data[key] = value;
        }
    }

    function send() {
        // Egyszerre csak egy uzenet legyen uton.
        // Ha a visszajelzes elmarad (pl. megszakadt a Bluetooth), 30 mp utan ujra kuldunk (surubben a kuldesi sor betelik),
        // kulonben a kuldes orokre leallna.
        if (pending && ticks - sentAt < 30) {
            return;
        }
        pending = true;
        sentAt = ticks;
        Comm.transmit(values(), null, new Sent());
    }
}
