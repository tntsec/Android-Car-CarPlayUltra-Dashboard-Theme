package com.xlsyn.pillmask;

import android.graphics.Path;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 极简 SVG path 解析器：支持 M/m L/l H/h V/v C/c S/s Q/q T/t Z/z，把图标路径字符串转成 Android Path */
public final class SvgPath {

    private static final Pattern TOKEN = Pattern.compile(
            "[MmLlHhVvCcSsQqTtZz]|[-+]?(?:\\d*\\.\\d+|\\d+\\.?)(?:[eE][-+]?\\d+)?");

    private SvgPath() {
    }

    public static Path parse(String d) {
        Path path = new Path();
        if (d == null) {
            return path;
        }
        List<String> tok = new ArrayList<String>();
        Matcher m = TOKEN.matcher(d);
        while (m.find()) {
            tok.add(m.group());
        }
        int i = 0;
        char cmd = 0;
        float cx = 0f, cy = 0f;       // 当前点
        float sx = 0f, sy = 0f;       // 子路径起点
        float lastCx = 0f, lastCy = 0f; // 上一个控制点
        char lastCmd = 0;
        while (i < tok.size()) {
            String t = tok.get(i);
            char c0 = t.charAt(0);
            if (Character.isLetter(c0)) {
                cmd = c0;
                i++;
                if (cmd == 'Z' || cmd == 'z') {
                    path.close();
                    cx = sx;
                    cy = sy;
                    lastCmd = cmd;
                    continue;
                }
            }
            boolean rel = Character.isLowerCase(cmd);
            char up = Character.toUpperCase(cmd);
            try {
                switch (up) {
                    case 'M': {
                        float x = f(tok, i), y = f(tok, i + 1);
                        i += 2;
                        if (rel) { x += cx; y += cy; }
                        cx = x; cy = y; sx = x; sy = y;
                        path.moveTo(cx, cy);
                        lastCmd = cmd;
                        cmd = rel ? 'l' : 'L'; // 后续坐标对按直线处理
                        continue;
                    }
                    case 'L': {
                        float x = f(tok, i), y = f(tok, i + 1);
                        i += 2;
                        if (rel) { x += cx; y += cy; }
                        cx = x; cy = y;
                        path.lineTo(cx, cy);
                        break;
                    }
                    case 'H': {
                        float x = f(tok, i);
                        i += 1;
                        if (rel) { x += cx; }
                        cx = x;
                        path.lineTo(cx, cy);
                        break;
                    }
                    case 'V': {
                        float y = f(tok, i);
                        i += 1;
                        if (rel) { y += cy; }
                        cy = y;
                        path.lineTo(cx, cy);
                        break;
                    }
                    case 'C': {
                        float x1 = f(tok, i), y1 = f(tok, i + 1);
                        float x2 = f(tok, i + 2), y2 = f(tok, i + 3);
                        float x = f(tok, i + 4), y = f(tok, i + 5);
                        i += 6;
                        if (rel) { x1 += cx; y1 += cy; x2 += cx; y2 += cy; x += cx; y += cy; }
                        path.cubicTo(x1, y1, x2, y2, x, y);
                        lastCx = x2; lastCy = y2;
                        cx = x; cy = y;
                        break;
                    }
                    case 'S': {
                        float x2 = f(tok, i), y2 = f(tok, i + 1);
                        float x = f(tok, i + 2), y = f(tok, i + 3);
                        i += 4;
                        if (rel) { x2 += cx; y2 += cy; x += cx; y += cy; }
                        float x1 = cx, y1 = cy;
                        char lc = Character.toUpperCase(lastCmd);
                        if (lc == 'C' || lc == 'S') {
                            x1 = 2 * cx - lastCx;
                            y1 = 2 * cy - lastCy;
                        }
                        path.cubicTo(x1, y1, x2, y2, x, y);
                        lastCx = x2; lastCy = y2;
                        cx = x; cy = y;
                        break;
                    }
                    case 'Q': {
                        float x1 = f(tok, i), y1 = f(tok, i + 1);
                        float x = f(tok, i + 2), y = f(tok, i + 3);
                        i += 4;
                        if (rel) { x1 += cx; y1 += cy; x += cx; y += cy; }
                        path.quadTo(x1, y1, x, y);
                        lastCx = x1; lastCy = y1;
                        cx = x; cy = y;
                        break;
                    }
                    case 'T': {
                        float x = f(tok, i), y = f(tok, i + 1);
                        i += 2;
                        if (rel) { x += cx; y += cy; }
                        float x1 = cx, y1 = cy;
                        char lc = Character.toUpperCase(lastCmd);
                        if (lc == 'Q' || lc == 'T') {
                            x1 = 2 * cx - lastCx;
                            y1 = 2 * cy - lastCy;
                        }
                        path.quadTo(x1, y1, x, y);
                        lastCx = x1; lastCy = y1;
                        cx = x; cy = y;
                        break;
                    }
                    default:
                        return path;
                }
                lastCmd = cmd;
            } catch (IndexOutOfBoundsException e) {
                return path;
            }
        }
        return path;
    }

    private static float f(List<String> tok, int i) {
        return Float.parseFloat(tok.get(i));
    }
}
