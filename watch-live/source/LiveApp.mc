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
        setPlan(getProperty("route"), getProperty("routeAt"));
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
        plan = null;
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
            "time" => info.timerTime, "dist" => info.elapsedDistance, "avg" => info.averageSpeed, "max" => info.maxSpeed,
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
        if (info.currentPower != null) {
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
            power = (1.04 * weight() * speed).toNumber();
        } else if (speed != null && sport == 2) {
            power = (0.52 * weight() * speed).toNumber();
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
        // Ha a visszajelzes elmarad (pl. megszakadt a Bluetooth), 10 mp utan ujra kuldunk,
        // kulonben a kuldes orokre leallna.
        if (pending && ticks - sentAt < 10) {
            return;
        }
        pending = true;
        sentAt = ticks;
        Comm.transmit(values(), null, new Sent());
    }
}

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
        big(dc, cx, 11, ink(app), clock, w, Gfx.FONT_NUMBER_MILD);
        // Az ido ket oldalan az ora es a toltottseg.
        var now = System.getClockTime();
        text(dc, w * 23 / 100, 22, Gfx.FONT_XTINY, soft(app), now.hour.format("%d") + ":" + now.min.format("%02d"));
        text(dc, w * 77 / 100, 22, Gfx.FONT_XTINY, soft(app), System.getSystemStats().battery.format("%.0f") + "%");

        // Felso ket mezo.
        for (var i = 0; i < 2; i++) {
            var id = app.field(i);
            var x = w * (i == 0 ? 29 : 71) / 100;
            big(dc, x, 42, color(app, id), value(app, data, id), w * 40 / 100, Gfx.FONT_NUMBER_MILD);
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
        var labels = [ "km/h", "km", "bpm", "AVG km/h", "CAD", "WATT", "GRADE",
            "ALT m", "ASC m", "KCAL", "MAX km/h", "AVG HR", "CLOCK" ];
        if (App.getApp().miles()) {
            labels[0] = "mph";
            labels[1] = "mi";
            labels[3] = "AVG mph";
            labels[10] = "MAX mph";
        }
        if (App.getApp().onFoot()) {
            labels[0] = "min/" + App.getApp().distanceUnit();
            labels[3] = "AVG /" + App.getApp().distanceUnit();
            labels[4] = "STEPS";
            labels[10] = "BEST /" + App.getApp().distanceUnit();
        }
        return labels[id];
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
            return number(app.grade, 1, "%+.1f");
        } else if (id == 7) {
            return number(info.altitude, 1, "%.0f");
        } else if (id == 8) {
            return number(info.totalAscent, 1, "%.0f");
        } else if (id == 9) {
            return number(info.calories, 1, "%d");
        } else if (id == 10) {
            return app.speedText(info.maxSpeed);
        } else if (id == 11) {
            return number(info.averageHeartRate, 1, "%d");
        }
        var now = System.getClockTime();
        return now.hour.format("%d") + ":" + now.min.format("%02d");
    }

    // Mezonkent allando szin: sotet hatteren elenk, vilagoson sotet arnyalat.
    hidden function color(app, id) {
        var dark = [ 0x55FF55, 0xFFFF00, 0xFF5555, 0x00FFFF, 0xFF55FF, 0xFFAA00, 0xFFAAAA,
            0xFFFFFF, 0xFFAA00, 0x55FF55, 0x55FF55, 0xFF5555, 0xFFFFFF ];
        var bright = [ 0x005500, 0x000000, 0xAA0000, 0x0000AA, 0x550055, 0xAA5500, 0x550000,
            0x000000, 0xAA5500, 0x005500, 0x005500, 0xAA0000, 0x000000 ];
        return app.light() ? bright[id] : dark[id];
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
        var code = value.toCharArray()[0];
        var font = (code >= '0' && code <= '9') ? Gfx.FONT_NUMBER_MILD : Gfx.FONT_LARGE;
        if (dc.getTextWidthInPixels(value, font) > room) {
            font = Gfx.FONT_MEDIUM;
        }
        text(dc, x, y, font, color, value);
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
        var font = dc.getTextWidthInPixels(value, Gfx.FONT_NUMBER_MILD) > 50 || value.substring(0, 1).equals("+") ? Gfx.FONT_MEDIUM : Gfx.FONT_NUMBER_MILD;
        text(dc, x, y - 4, font, color, value);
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
        stroke(dc, x, y + 20, font, value, Gfx.TEXT_JUSTIFY_CENTER | Gfx.TEXT_JUSTIFY_VCENTER);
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
            [ "IMPACT G", app.shownImpact > 0 ? app.shownImpact.format("%.1f") : "--", app.topImpact > 0 ? app.topImpact.format("%.1f") : "--" ],
            [ "ACCEL", (now > 0 ? now : 0.0).format("%.1f"), app.topAccel.format("%.1f") ],
            [ "BRAKE", (now < 0 ? -now : 0.0).format("%.1f"), app.topBrake.format("%.1f") ]
        ];
        for (var r = 0; r < rows.size(); r++) {
            var y = 50 + r * 44;
            line(dc, y - 2, w);
            var color = tone(app, [ Gfx.COLOR_RED, Gfx.COLOR_GREEN, Gfx.COLOR_ORANGE ][r]);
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
            [ "SUNSET IN", daylight(app), "WATCH %", System.getSystemStats().battery.format("%.0f"), Gfx.COLOR_YELLOW, Gfx.COLOR_GREEN ]
        ];
        pairs(dc, app, rows, ebike ? 50 : 36, ebike ? 49 : 55);

        line(dc, 149, w);
        var clock = System.getClockTime();
        text(dc, w / 2, 150, Gfx.FONT_NUMBER_MEDIUM, ink(app), clock.hour.format("%d") + ":" + clock.min.format("%02d"));
        if (app.temperature != null) {
            text(dc, w / 2, 195, Gfx.FONT_XTINY, soft(app), app.temperature.format("%.0f") + " C");
        }
    }

    // Napnyugtaig hatralevo ido (o:pp) a helybol es a datumbol; sotetben "DARK".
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
        var left = (sunset - sunrise - up) / 60;
        return (left / 60).format("%d") + ":" + (left % 60).format("%02d");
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
        var columns = [ w * 23 / 100, w / 2, w * 77 / 100 ];
        var heads = [ "NOW", "AVG", "MAX" ];
        for (var i = 0; i < 3; i++) {
            // A felso sorban szukebb a kor: a fejlec beljebb kerul.
            text(dc, w * (30 + i * 20) / 100, 21, Gfx.FONT_XTINY, soft(app), heads[i]);
        }
        var average = app.averagePower();
        var rows = [
            [ app.onFoot() ? "min/" + app.distanceUnit() : app.speedUnit(), app.speedText(data["spd"]), app.speedText(info.averageSpeed), app.speedText(info.maxSpeed), Gfx.COLOR_BLUE ],
            [ "bpm", number(data["hr"], 1, "%d"), number(info.averageHeartRate, 1, "%d"), number(info.maxHeartRate, 1, "%d"), Gfx.COLOR_RED ],
            [ "WATT", number(data["pow"], 1, "%d"), number(average, 1, "%d"), number(app.maxPower, 1, "%d"), Gfx.COLOR_ORANGE ]
        ];
        for (var r = 0; r < rows.size(); r++) {
            var y = 40 + r * 51;
            line(dc, y - 2, w);
            text(dc, w / 2, y, Gfx.FONT_XTINY, rows[r][4], rows[r][0]);
            for (var i = 0; i < 3; i++) {
                // Ha nem fer el az oszlopban, kisebb betu, hogy ne logjon a szomszedba.
                figure(dc, columns[i], y + 15, app.light() ? Gfx.COLOR_BLACK : (i == 0 ? rows[r][4] : ink(app)), rows[r][i + 1], w * 27 / 100);
            }
        }
        text(dc, w / 2, 192, Gfx.FONT_XTINY, soft(app),
            app.onFoot() ? "STEPS " + number(app.steps(), 1, "%d") : "CAD " + number(data["cad"], 1, "%d"));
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
            [ "VO2max", number(app.vo2, 1, "%.1f"), "KCAL", number(info.calories, 1, "%d"), Gfx.COLOR_BLUE, Gfx.COLOR_PINK ]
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
                var x = w * (i == 0 ? 30 : 70) / 100;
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

function showPauseMenu() {
    var menu = new Ui.Menu();
    menu.setTitle("Paused");
    menu.addItem("Resume", :resume);
    menu.addItem("Stop and save", :save);
    menu.addItem("Discard", :discard);
    Ui.pushView(menu, new PauseMenu(), Ui.SLIDE_UP);
}

class PauseMenu extends Ui.MenuInputDelegate {
    function initialize() {
        MenuInputDelegate.initialize();
    }

    function onMenuItem(item) {
        var app = App.getApp();
        if (item == :resume) {
            app.start();
        } else if (item == :save) {
            app.save();
        } else if (item == :discard) {
            app.discard();
        }
    }
}

function showSettings() {
    var app = App.getApp();
    var limit = app.setting("autopause", 0);
    var menu = new Ui.Menu();
    menu.setTitle("Settings");
    // Sorrend hasznalati gyakorisag szerint: elol, ami menet kozben valtozik; az egyszeri beallitas almenuben.
    if (app.sport == 0 && app.setting("bike", 0) == 0) {
        menu.addItem("Assist: " + app.assistNames()[app.setting("assist", 3)], :assist);
    }
    if (app.sport == 0) {
        menu.addItem("Surface: " + [ "road", "gravel", "trail", "mud" ][app.setting("surface", 2)], :surface);
    }
    menu.addItem([ "Bike", "Run", "Walk" ][app.sport] + " fields", :fields);
    menu.addItem(limit == 0 ? "Auto pause: off" : "Auto pause: " + (app.miles() ? (limit / 1.609344).format("%.1f") : limit) + " " + app.speedUnit(), :autopause);
    menu.addItem(app.setting("backlight", 0) == 1 ? "Light: always" : "Light: button", :backlight);
    menu.addItem(app.light() ? "Theme: light" : "Theme: dark", :theme);
    if (app.plan != null) {
        menu.addItem("Remove route", :noRoute);
    }
    menu.addItem("My setup", :setup);
    Ui.pushView(menu, new SettingsMenu(), Ui.SLIDE_UP);
}

function showSetup() {
    var app = App.getApp();
    var menu = new Ui.Menu();
    menu.setTitle("My setup");
    if (app.sport == 0) {
        menu.addItem("Bike: " + app.bikeNames()[app.setting("bike", 0)], :bike);
        menu.addItem("Bike weight: " + app.mass(app.bikeWeight()), :bikeWeight);
        if (app.setting("bike", 0) == 0) {
            menu.addItem(app.setting("limit", 1) == 1 ? "Limit: 25 km/h" : "Limit: none", :limit);
            menu.addItem("E-bike battery: " + app.setting("capacity", 625) + " Wh", :capacity);
            menu.addItem("E-bike charge: " + app.setting("charge", 100) + " %", :charge);
        }
    }
    menu.addItem("Weight", :weight);
    menu.addItem("Rest HR: " + app.setting("restHeart", 60), :restHeart);
    menu.addItem("Max HR: " + app.setting("maxHeart", 190), :maxHeart);
    Ui.pushView(menu, new SettingsMenu(), Ui.SLIDE_LEFT);
}

class SettingsMenu extends Ui.MenuInputDelegate {
    function initialize() {
        MenuInputDelegate.initialize();
    }

    function onMenuItem(item) {
        var app = App.getApp();
        if (item == :setup) {
            showSetup();
        } else if (item == :noRoute) {
            app.deleteProperty("route");
            app.deleteProperty("routeAt");
            app.setPlan(null, null);
        } else if (item == :backlight) {
            var on = app.setting("backlight", 0) == 1;
            app.setProperty("backlight", on ? 0 : 1);
            if (on && Attention has :backlight) {
                Attention.backlight(false);
            }
        } else if (item == :limit) {
            app.setProperty("limit", app.setting("limit", 1) == 1 ? 0 : 1);
            showSetup();
        } else if (item == :theme) {
            app.setProperty("light", !app.light());
        } else if (item == :autopause) {
            // Listabol: FEL/LE lepked, START valaszt.
            var choices = new Ui.Menu();
            choices.setTitle("Auto pause");
            choices.addItem("Off", :ap0);
            choices.addItem(App.getApp().miles() ? "1.9 mph" : "3 km/h", :ap3);
            choices.addItem(App.getApp().miles() ? "2.5 mph" : "4 km/h", :ap4);
            choices.addItem(App.getApp().miles() ? "3.1 mph" : "5 km/h", :ap5);
            Ui.pushView(choices, new PauseDelegate(), Ui.SLIDE_LEFT);
        } else if (item == :fields) {
            var menu = new Ui.Menu();
            menu.setTitle([ "Bike", "Run", "Walk" ][app.sport] + ": slot");
            var places = [ "Top left", "Top right", "Big left", "Big right", "Bottom left", "Bottom mid", "Bottom right" ];
            var ids = [ :s0, :s1, :s2, :s3, :s4, :s5, :s6 ];
            for (var i = 0; i < places.size(); i++) {
                menu.addItem(places[i], ids[i]);
            }
            Ui.pushView(menu, new SlotMenu(), Ui.SLIDE_UP);
        } else if (item == :weight) {
            Ui.pushView(new WeightView("weight"), new WeightDelegate("weight"), Ui.SLIDE_UP);
        } else if (item == :restHeart) {
            Ui.pushView(new WeightView("restHeart"), new WeightDelegate("restHeart"), Ui.SLIDE_UP);
        } else if (item == :maxHeart) {
            Ui.pushView(new WeightView("maxHeart"), new WeightDelegate("maxHeart"), Ui.SLIDE_UP);
        } else if (item == :capacity) {
            Ui.pushView(new WeightView("capacity"), new WeightDelegate("capacity"), Ui.SLIDE_UP);
        } else if (item == :charge) {
            Ui.pushView(new WeightView("charge"), new WeightDelegate("charge"), Ui.SLIDE_UP);
        } else if (item == :bikeWeight) {
            Ui.pushView(new WeightView("bike"), new WeightDelegate("bike"), Ui.SLIDE_UP);
        } else if (item == :bike) {
            var bikes = new Ui.Menu();
            bikes.setTitle("Which bike?");
            var labels = app.bikeNames();
            var keys = [ :b0, :b1, :b2, :b3 ];
            for (var i = 0; i < labels.size(); i++) {
                bikes.addItem(labels[i], keys[i]);
            }
            Ui.pushView(bikes, new BikeDelegate(), Ui.SLIDE_LEFT);
        } else if (item == :assist) {
            var assists = new Ui.Menu();
            assists.setTitle("E-bike assist");
            var names = app.assistNames();
            var keys = [ :m0, :m1, :m2, :m3, :m4 ];
            for (var i = 0; i < names.size(); i++) {
                assists.addItem(names[i], keys[i]);
            }
            Ui.pushView(assists, new AssistDelegate(), Ui.SLIDE_LEFT);
        } else if (item == :surface) {
            var surfaces = new Ui.Menu();
            surfaces.setTitle("Surface");
            surfaces.addItem("Road", :road);
            surfaces.addItem("Gravel", :gravel);
            surfaces.addItem("Trail", :trail);
            surfaces.addItem("Mud", :mud);
            Ui.pushView(surfaces, new SurfaceDelegate(), Ui.SLIDE_LEFT);
        }
    }
}

class SlotMenu extends Ui.MenuInputDelegate {
    function initialize() {
        MenuInputDelegate.initialize();
    }

    function onMenuItem(item) {
        var ids = [ :s0, :s1, :s2, :s3, :s4, :s5, :s6 ];
        var slot = 0;
        for (var i = 0; i < ids.size(); i++) {
            if (item == ids[i]) {
                slot = i;
            }
        }
        var menu = new Ui.Menu();
        menu.setTitle("Show what?");
        var names = [ "Speed", "Distance", "Heart rate", "Avg speed", "Cadence", "Watt", "Grade",
            "Altitude", "Ascent", "Calories", "Max speed", "Avg HR", "Clock" ];
        var choices = [ :f0, :f1, :f2, :f3, :f4, :f5, :f6, :f7, :f8, :f9, :f10, :f11, :f12 ];
        for (var i = 0; i < names.size(); i++) {
            menu.addItem(names[i], choices[i]);
        }
        Ui.pushView(menu, new FieldMenu(slot), Ui.SLIDE_UP);
    }
}

class FieldMenu extends Ui.MenuInputDelegate {
    hidden var slot;

    function initialize(place) {
        MenuInputDelegate.initialize();
        slot = place;
    }

    function onMenuItem(item) {
        var choices = [ :f0, :f1, :f2, :f3, :f4, :f5, :f6, :f7, :f8, :f9, :f10, :f11, :f12 ];
        for (var i = 0; i < choices.size(); i++) {
            if (item == choices[i]) {
                var app = App.getApp();
                app.setProperty("f2_" + slot + "_" + app.sport, i);
            }
        }
    }
}

// START: inditas, ujra: szunet es menu. BACK: kor, allo helyzetben kilepes.
// FEL/LE: sportag inditas elott. Hosszan FEL: testsuly.
class LiveDelegate extends Ui.BehaviorDelegate {
    function initialize() {
        BehaviorDelegate.initialize();
    }

    // fenix 3 HR: nincs erintokijelzo, a viselkedes-esemenyek maguk a gombok.
    (:small)
    function onSelect() {
        return select();
    }

    (:small)
    function onBack() {
        return back();
    }

    // Erintokijelzos orakon csak a fizikai gomb indithat, allithat meg vagy kezdhet kort:
    // a veletlen erintes es huzas ne csinaljon semmit. A false utan jon az onKey / onTap / onSwipe.
    (:big)
    function onSelect() {
        return false;
    }

    (:big)
    function onBack() {
        return false;
    }

    (:big)
    function onKey(event) {
        if (event.getKey() == Ui.KEY_ENTER) {
            return select();
        }
        if (event.getKey() == Ui.KEY_ESC) {
            return back();
        }
        return false;
    }

    (:big)
    function onTap(event) {
        return true;
    }

    // Inditas elott a huzas tovabbra is visszalep (kilep).
    (:big)
    function onSwipe(event) {
        return App.getApp().session != null;
    }

    hidden function select() {
        var app = App.getApp();
        if (app.finish > 0) {
            app.advance();
        } else if (app.session == null) {
            app.start();
        } else {
            app.pause();
            showPauseMenu();
        }
        return true;
    }

    hidden function back() {
        var app = App.getApp();
        if (app.finish > 0) {
            app.advance();
            return true;
        }
        if (app.session == null) {
            return false;
        }
        if (app.recording()) {
            app.lap();
        } else {
            showPauseMenu();
        }
        return true;
    }

    function onMenu() {
        if (App.getApp().finish > 0) {
            return true;
        }
        showSettings();
        return true;
    }

    function onNextPage() {
        return change(1);
    }

    function onPreviousPage() {
        return change(2);
    }

    hidden function change(step) {
        var app = App.getApp();
        if (app.finish > 0) {
            return true;
        }
        if (app.session == null) {
            // Inditas elott: bike, run, walk, es ha van utvonal, a terkep.
            if (app.page != 0) {
                app.page = 0;
                app.sport = step == 1 ? 0 : 2;
            } else if (app.plan != null && ((step == 1 && app.sport == 2) || (step == 2 && app.sport == 0))) {
                app.page = 4;
            } else {
                app.sport = (app.sport + step) % 3;
            }
            app.saved = false;
            Ui.requestUpdate();
        } else {
            // Rogzites kozben lapozas: fo, most/atlag/max, magassag, (mozgas), energia, korok, utvonal.
            var order = app.sport == 0 ? [ 0, 1, 2, 5, 6, 3, 4 ] : [ 0, 1, 2, 6, 3, 4 ];
            var at = 0;
            for (var i = 0; i < order.size(); i++) {
                if (order[i] == app.page) {
                    at = i;
                }
            }
            app.page = order[(at + (step == 1 ? 1 : order.size() - 1)) % order.size()];
            Ui.requestUpdate();
        }
        return true;
    }
}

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

    // Beallitas utan vissza a My setup menube, a friss ertekekkel.
    function onSelect() {
        Ui.popView(Ui.SLIDE_IMMEDIATE);
        showSetup();
        return true;
    }

    function onBack() {
        return onSelect();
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

class PauseDelegate extends Ui.MenuInputDelegate {
    function initialize() {
        MenuInputDelegate.initialize();
    }

    function onMenuItem(item) {
        var limit = item == :ap3 ? 3 : (item == :ap4 ? 4 : (item == :ap5 ? 5 : 0));
        App.getApp().setProperty("autopause", limit);
    }
}

class BikeDelegate extends Ui.MenuInputDelegate {
    function initialize() {
        MenuInputDelegate.initialize();
    }

    function onMenuItem(item) {
        var bike = item == :b1 ? 1 : (item == :b2 ? 2 : (item == :b3 ? 3 : 0));
        App.getApp().setProperty("bike", bike);
        showSetup();
    }
}

class AssistDelegate extends Ui.MenuInputDelegate {
    function initialize() {
        MenuInputDelegate.initialize();
    }

    function onMenuItem(item) {
        var mode = item == :m0 ? 0 : (item == :m1 ? 1 : (item == :m2 ? 2 : (item == :m4 ? 4 : 3)));
        App.getApp().setProperty("assist", mode);
    }
}

class SurfaceDelegate extends Ui.MenuInputDelegate {
    function initialize() {
        MenuInputDelegate.initialize();
    }

    function onMenuItem(item) {
        var surface = item == :road ? 0 : (item == :gravel ? 1 : (item == :mud ? 3 : 2));
        App.getApp().setProperty("surface", surface);
    }
}

// A rajzolas 218 kepontos korre keszult; nagyobb kijelzon ez a reteg nagyitja fel.
(:small)
function canvas(screen) {
    return screen;
}

(:big)
function canvas(screen) {
    return new Scaled(screen);
}

// A nagyobb orak rendszerbetui aranyaiban nagyobbak, ezert a fenix 3 HR magassagaihoz
// igazitott vektorbetukkel rajzolunk.
(:big)
var vectors = {};

(:big)
class Scaled {
    hidden var dc;
    hidden var k;

    function initialize(screen) {
        dc = screen;
        k = screen.getWidth() / 218.0;
    }

    // [betu, az eredeti sor magassaga 218-as kijelzon]
    hidden function pick(font) {
        var size = 17;
        var height = 18;
        if (font == Gfx.FONT_SMALL) {
            size = 22;
            height = 26;
        } else if (font == Gfx.FONT_MEDIUM) {
            size = 25;
            height = 29;
        } else if (font == Gfx.FONT_LARGE) {
            size = 31;
            height = 38;
        } else if (font == Gfx.FONT_NUMBER_MILD) {
            size = 28;
            height = 32;
        } else if (font == Gfx.FONT_NUMBER_MEDIUM) {
            size = 43;
            height = 60;
        }
        if (!vectors.hasKey(size)) {
            var made = Gfx.getVectorFont({ :face => [ "RobotoCondensedBold", "RobotoCondensedRegular", "RobotoRegular" ], :size => (size * k).toNumber() });
            vectors.put(size, made == null ? font : made);
        }
        return [ vectors.get(size), height ];
    }

    function getWidth() {
        return 218;
    }

    function getHeight() {
        return 218;
    }

    function setColor(front, back) {
        dc.setColor(front, back);
    }

    function setPenWidth(width) {
        var wide = (width * k + 0.5).toNumber();
        dc.setPenWidth(wide);
    }

    function clear() {
        dc.clear();
    }

    function drawText(x, y, font, value, justify) {
        var used = pick(font);
        var top = y * k;
        if ((justify & Gfx.TEXT_JUSTIFY_VCENTER) == 0) {
            // Ugyanarra a kozepvonalra, ahova az eredeti betu kerulne.
            top += (used[1] * k - dc.getFontHeight(used[0])) / 2;
        }
        dc.drawText(x * k, top, used[0], value, justify);
    }

    function drawLine(x1, y1, x2, y2) {
        dc.drawLine(x1 * k, y1 * k, x2 * k, y2 * k);
    }

    function fillRectangle(x, y, width, height) {
        dc.fillRectangle(x * k, y * k, width * k + 1, height * k + 1);
    }

    function fillCircle(x, y, radius) {
        dc.fillCircle(x * k, y * k, radius * k);
    }

    function getTextWidthInPixels(value, font) {
        return dc.getTextWidthInPixels(value, pick(font)[0]) / k;
    }
}
