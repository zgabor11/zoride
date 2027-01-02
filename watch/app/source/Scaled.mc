using Toybox.Graphics as Gfx;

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
