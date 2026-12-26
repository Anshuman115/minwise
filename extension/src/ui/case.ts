/** The case at small sizes, where a photograph would turn to mush. The lock sits lower and red when it is down. */
export const caseDrawing = (locked = false) => `<svg class="case" viewBox="0 0 32 32" aria-hidden="true" focusable="false" xmlns="http://www.w3.org/2000/svg">
<rect x="19" y="${locked ? 3.4 : 1.2}" width="8.5" height="7" rx="1.6" fill="${locked ? '#c8402f' : '#7c8073'}"/>
<rect x="1.4" y="5.4" width="29.2" height="25.2" rx="6.4" fill="#1b1d18" stroke="#a4a79b" stroke-width="1.6"/>
<rect x="5" y="9" width="22" height="18" rx="3.4" fill="#363a31"/>
<circle cx="16" cy="18" r="3.1" fill="#d5d7cd"/><path d="m14.6 19.4 2.8-2.8" stroke="#363a31" stroke-width="1.2"/>
</svg>`;
