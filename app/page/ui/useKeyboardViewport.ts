// SPDX-License-Identifier: MIT
// Real code from the Demi page, cleaned for this repo.
"use client";

import { useEffect, useState, type CSSProperties } from "react";

/**
 * Keeps a full-height chat view (DemiApp) above the phone's on-screen keyboard.
 *
 * Phones report the keyboard in different ways, so v2 (2026-11-14) checks three:
 *  1. "visual":  the visual viewport shrinks but the layout does not (Chrome's old default, iOS Safari).
 *  2. "layout":  the window itself shrinks while a text field has focus (layout.tsx asks Chrome for
 *                interactive-widget=resizes-content; Android WebView apps with adjustResize do the same).
 *  3. "assumed": nothing changes at all (some Android WebView wrappers draw the keyboard over the page).
 *                Once a text field has had focus for ASSUME_MS on a touch screen with no change seen,
 *                assume the keyboard covers the lower part of the screen and keep the view above it.
 * While open, the view is pinned to the visible area and <html> gets "kb-open" (hides the phone tab bar).
 * Add ?kbdebug=1 to the URL to show the live numbers at the top of the screen; ?kbdebug=0 turns it off.
 */

type Mode = "visual" | "layout" | "assumed";
type Box = { top: number; height: number; mode: Mode };
type VirtualKeyboardLike = EventTarget & { boundingRect?: DOMRect };

const MIN_KEYBOARD = 120; // px; the URL bar showing or hiding moves the page about 56
const ASSUME_MS = 500;
const DEBUG_KEY = "cc-kbdebug";

function isTextField(el: Element | null): boolean {
  if (el instanceof HTMLTextAreaElement) return !el.disabled && !el.readOnly;
  if (el instanceof HTMLInputElement) {
    return /^(text|search|url|email|tel|password|number)$/.test(el.type) && !el.disabled && !el.readOnly;
  }
  return el instanceof HTMLElement && el.isContentEditable;
}

function debugEnabled(): boolean {
  try {
    const q = new URLSearchParams(window.location.search).get("kbdebug");
    if (q === "1") localStorage.setItem(DEBUG_KEY, "1");
    if (q === "0") localStorage.removeItem(DEBUG_KEY);
    return localStorage.getItem(DEBUG_KEY) === "1";
  } catch {
    return false;
  }
}

export function useKeyboardViewport(): { open: boolean; style: CSSProperties | undefined } {
  const [box, setBox] = useState<Box | null>(null);

  useEffect(() => {
    const vv = window.visualViewport;
    const vk = (navigator as Navigator & { virtualKeyboard?: VirtualKeyboardLike }).virtualKeyboard;
    const coarse = window.matchMedia?.("(pointer: coarse)").matches ?? false;
    const tallest = new Map<number, number>(); // innerWidth -> tallest innerHeight seen (a fold or rotation changes the width)
    let focused = isTextField(document.activeElement);
    let focusAt = focused ? performance.now() : 0;
    let realSeen = false; // a real keyboard signal arrived during this focus, so never fall back to "assumed"
    let raf = 0;
    let assumeTimer: ReturnType<typeof setTimeout> | undefined;
    let blurTimer: ReturnType<typeof setTimeout> | undefined;

    let dbg: HTMLDivElement | null = null;
    if (debugEnabled()) {
      dbg = document.createElement("div");
      dbg.id = "kb-debug";
      Object.assign(dbg.style, {
        position: "fixed", left: "0", right: "0", top: "0", zIndex: "99999", pointerEvents: "none",
        background: "rgba(0,0,0,0.85)", color: "#7CFC00", font: "10px/1.3 monospace",
        whiteSpace: "pre-wrap", wordBreak: "break-all", padding: "2px 4px",
      } as Partial<CSSStyleDeclaration>);
      document.body.appendChild(dbg);
    }

    const measure = (): Box | null => {
      const iw = window.innerWidth;
      const ih = window.innerHeight;
      const base = Math.max(tallest.get(iw) ?? 0, ih);
      tallest.set(iw, base);
      const vh = vv ? vv.height : ih;
      const top = vv ? vv.offsetTop : 0;
      if (vv && vv.scale >= 1.05) return null; // pinch-zoomed: leave the page alone
      if (document.documentElement.clientHeight - vh > MIN_KEYBOARD) return { top, height: vh, mode: "visual" };
      if (!focused) return null;
      if (base - ih > MIN_KEYBOARD) return { top, height: vh, mode: "layout" };
      const kbH = vk?.boundingRect?.height ?? 0;
      if (kbH > MIN_KEYBOARD) return { top, height: Math.max(ih - kbH, 120), mode: "layout" };
      if (coarse && !realSeen && performance.now() - focusAt >= ASSUME_MS) {
        return { top, height: ih * (ih > iw ? 0.5 : 0.4), mode: "assumed" };
      }
      return null;
    };

    const showDebug = (b: Box | null) => {
      if (!dbg) return;
      const ua = navigator.userAgent;
      const meta = document.querySelector('meta[name="viewport"]')?.getAttribute("content") ?? "";
      dbg.style.top = `${Math.round(vv?.offsetTop ?? 0)}px`;
      dbg.textContent =
        `kb:${b?.mode ?? "none"} focus:${focused ? 1 : 0} real:${realSeen ? 1 : 0} coarse:${coarse ? 1 : 0}\n` +
        `inner:${window.innerWidth}x${window.innerHeight} tallest:${tallest.get(window.innerWidth) ?? "-"} ` +
        `client:${document.documentElement.clientHeight} vv:${vv ? `${Math.round(vv.height)}@${Math.round(vv.offsetTop)} x${vv.scale.toFixed(2)}` : "none"}\n` +
        `screen:${screen.width}x${screen.height} dpr:${window.devicePixelRatio} vk:${vk ? Math.round(vk.boundingRect?.height ?? 0) : "none"} ` +
        `rc:${meta.includes("resizes-content") ? 1 : 0} webview:${/; wv\)/.test(ua) ? 1 : 0} ` +
        `standalone:${window.matchMedia?.("(display-mode: standalone)").matches ? 1 : 0}\n${ua.slice(-110)}`;
    };

    const update = () => {
      cancelAnimationFrame(raf);
      raf = requestAnimationFrame(() => {
        const b = measure();
        if (b && b.mode !== "assumed") realSeen = true;
        document.documentElement.classList.toggle("kb-open", !!b);
        setBox((prev) => {
          if (!b) return null;
          const next = { top: Math.round(b.top), height: Math.round(b.height), mode: b.mode };
          return prev && prev.top === next.top && prev.height === next.height && prev.mode === next.mode ? prev : next;
        });
        showDebug(b);
      });
    };

    const onFocusIn = (e: FocusEvent) => {
      clearTimeout(blurTimer);
      if (!isTextField(e.target as Element)) return;
      if (!focused) {
        focused = true;
        focusAt = performance.now();
        realSeen = false;
      }
      clearTimeout(assumeTimer);
      assumeTimer = setTimeout(update, ASSUME_MS + 50);
      update();
    };
    const onFocusOut = () => {
      clearTimeout(blurTimer);
      blurTimer = setTimeout(() => {
        if (isTextField(document.activeElement)) return;
        focused = false;
        clearTimeout(assumeTimer);
        update();
      }, 100);
    };

    update();
    if (focused) assumeTimer = setTimeout(update, ASSUME_MS + 50);
    vv?.addEventListener("resize", update);
    vv?.addEventListener("scroll", update);
    window.addEventListener("resize", update);
    vk?.addEventListener("geometrychange", update);
    document.addEventListener("focusin", onFocusIn);
    document.addEventListener("focusout", onFocusOut);
    return () => {
      cancelAnimationFrame(raf);
      clearTimeout(assumeTimer);
      clearTimeout(blurTimer);
      vv?.removeEventListener("resize", update);
      vv?.removeEventListener("scroll", update);
      window.removeEventListener("resize", update);
      vk?.removeEventListener("geometrychange", update);
      document.removeEventListener("focusin", onFocusIn);
      document.removeEventListener("focusout", onFocusOut);
      document.documentElement.classList.remove("kb-open");
      dbg?.remove();
    };
  }, []);

  return {
    open: !!box,
    style: box ? { position: "fixed", top: box.top, left: 0, right: 0, height: box.height, zIndex: 40 } : undefined,
  };
}
