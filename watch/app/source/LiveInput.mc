using Toybox.Application as App;
using Toybox.WatchUi as Ui;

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
