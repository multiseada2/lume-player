// This script runs only in the Lume video WebView, never on Google sign-in.
(() => {
  if (window !== window.top || location.origin !== 'https://www.youtube.com') return;
  function mount() {
    const style = document.createElement('style');
    style.textContent = `
      html, ytd-app {
        --yt-spec-base-background: #141020;
        --yt-spec-raised-background: #241c36;
        --yt-spec-static-brand-red: #ff9145;
        --yt-spec-text-primary: #faf8ff;
        --yt-spec-text-secondary: #c8bfd9;
        --yt-spec-general-background-a: #141020;
        --yt-spec-general-background-b: #1e182c;
      }
      ytd-masthead #background { background: #191329e8 !important; backdrop-filter: blur(18px); }
      ytd-topbar-logo-renderer #logo-icon, ytd-topbar-logo-renderer #country-code { display:none !important }
      ytd-topbar-logo-renderer a#logo::before {
        content: "▶  Lume"; color: #ffb165; font: 700 22px system-ui; letter-spacing: -.6px;
      }
      ytd-thumbnail, ytd-watch-flexy #player-container-outer { border-radius: 16px; }
      ytd-ad-slot-renderer, ytd-promoted-sparkles-web-renderer, #masthead-ad,
      ytd-display-ad-renderer, ytd-in-feed-ad-layout-renderer, #player-ads,
      ytd-rich-item-renderer:has(ytd-ad-slot-renderer) { display:none !important; }
    `;
    document.head.append(style);
    // Leave the media timeline and playback speed to the player.
    let lastClick = -Infinity;
    function check() {
      const player = document.querySelector('#movie_player.ad-showing, #movie_player.ad-interrupting');
      if (!player) return;
      const button = player.querySelector('.ytp-skip-ad-button, .ytp-ad-skip-button-modern, .ytp-ad-skip-button');
      if (!button || button.disabled || button.getAttribute('aria-disabled') === 'true' ||
          !button.getClientRects().length || getComputedStyle(button).visibility !== 'visible') return;
      const now = performance.now();
      if (now - lastClick >= 1500) {
        lastClick = now;
        button.click();
      }
    }
    let timer;
    function schedule() {
      clearInterval(timer);
      if (!document.hidden) {
        check();
        timer = setInterval(check, 600);
      }
    }
    document.addEventListener('visibilitychange', schedule);
    schedule();
  }
  document.addEventListener('DOMContentLoaded', mount, {once:true});
})();
