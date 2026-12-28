/** The case at small sizes, where a photograph would turn to mush. The same drawing as ic_cover_case.xml. The lock is red when it is down. */
export const caseDrawing = (locked = false) => `<svg class="case" viewBox="1 4 74 74" aria-hidden="true" focusable="false" xmlns="http://www.w3.org/2000/svg">
<path fill="${locked ? '#c8402f' : '#7c8073'}" d="M46 5h16l5 5v12H40V11z"/>
<rect x="5" y="13.3" width="66" height="62.7" rx="15" fill="#1b1d18" stroke="#b4b7ab" stroke-width="2.6"/>
<rect x="12" y="20.5" width="52" height="48.5" rx="9" fill="#363a31"/>
<circle cx="38" cy="44.7" r="6" fill="#d5d7cd"/><path d="m35 47.7 6-6m-6 0 6 6" stroke="#363a31" stroke-width="1.8"/>
</svg>`;
