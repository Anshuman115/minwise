/** What a feed is on each site. Tested against path + query + hash, so single page apps can be told apart. */

/** X serves two layouts: timelines are a labelled section in both, with cells in one and list items in the other. */
const X_TIMELINE = ['main [data-testid="primaryColumn"] section[role="region"]', 'main section[aria-labelledby]:has(li[data-index])'];

export type Region = {
  id: string;
  title: string;
  /** Regular expression for path + query + hash. Missing means every page of the site. */
  path?: string;
  /** Elements that go away. Each is its own rule, so one bad selector cannot break the others. */
  hide: string[];
  /** The closed note is placed before this element. Regions without one just disappear. */
  note?: string;
  /** The first item opened on purpose stays open. The next one is the feed. */
  first?: boolean;
  /** Off until the user turns it on. */
  off?: boolean;
};

export type Site = { id: string; title: string; hosts: string[]; regions: Region[]; custom?: boolean };

export const builtin: Site[] = [
  {
    id: 'youtube', title: 'YouTube', hosts: ['www.youtube.com', 'm.youtube.com'],
    regions: [
      { id: 'home', title: 'Home feed', path: '^/(?:\\?|$)', hide: ['ytd-browse[page-subtype="home"] ytd-rich-grid-renderer', 'ytm-browse ytm-rich-grid-renderer'], note: 'ytd-browse[page-subtype="home"] ytd-rich-grid-renderer, ytm-browse ytm-rich-grid-renderer' },
      { id: 'shorts', title: 'Shorts after the first one', path: '^/shorts(?:/|$)', first: true, hide: ['ytd-shorts', 'ytm-shorts-video-sequence'], note: 'ytd-shorts, ytm-shorts-video-sequence' },
      { id: 'shelves', title: 'Shorts shelves and links', hide: ['ytd-rich-section-renderer:has(ytd-rich-shelf-renderer[is-shorts])', 'ytd-reel-shelf-renderer', 'grid-shelf-view-model:has(ytm-shorts-lockup-view-model)', 'ytd-guide-entry-renderer:has(a[title="Shorts"])', 'ytd-mini-guide-entry-renderer:has(a[href^="/shorts"])'] },
      { id: 'next', title: 'Suggested videos', path: '^/watch', hide: ['ytd-watch-next-secondary-results-renderer', '.ytp-endscreen-content', '.ytp-ce-element', '.ytp-fullscreen-grid', 'ytm-item-section-renderer[section-identifier="related-items"]'] },
      { id: 'explore', title: 'Trending and explore', path: '^/(?:feed/(?:trending|explore)|gaming)', hide: ['ytd-browse:not([page-subtype="home"])'], note: 'ytd-browse:not([page-subtype="home"])' },
      { id: 'subs', title: 'Subscriptions page', off: true, path: '^/feed/subscriptions', hide: ['ytd-browse[page-subtype="subscriptions"] ytd-rich-grid-renderer', 'ytd-browse[page-subtype="subscriptions"] ytd-section-list-renderer'], note: 'ytd-browse[page-subtype="subscriptions"] :is(ytd-rich-grid-renderer, ytd-section-list-renderer)' },
      { id: 'sidebar', title: 'Subscriptions in the sidebar', off: true, hide: ['ytd-guide-section-renderer:has(a[href="/feed/subscriptions"])'] },
      { id: 'comments', title: 'Comments', off: true, path: '^/watch', hide: ['ytd-comments#comments'] },
    ],
  },
  {
    id: 'instagram', title: 'Instagram', hosts: ['www.instagram.com'],
    regions: [
      // Messages live on /direct, so the whole main area can go without knowing how posts are built.
      { id: 'home', title: 'Home feed', path: '^/(?:\\?|$)', hide: ['main'], note: 'main' },
      { id: 'reels', title: 'Reels after the first one', path: '^/reels?(?:/|$)', first: true, hide: ['main'], note: 'main' },
      { id: 'explore', title: 'Explore', path: '^/explore/?(?:\\?|$)', hide: ['main'], note: 'main' },
      { id: 'links', title: 'Links to Reels and Explore', hide: ['a[href="/reels/"]', 'a[href="/explore/"]'] },
    ],
  },
  {
    id: 'x', title: 'X', hosts: ['x.com', 'twitter.com'],
    regions: [
      { id: 'home', title: 'Home timelines', path: '^/home', hide: X_TIMELINE, note: X_TIMELINE.join(', ') },
      { id: 'explore', title: 'Explore and trending', path: '^/explore', hide: X_TIMELINE, note: X_TIMELINE.join(', ') },
      { id: 'lists', title: 'Lists', path: '^/i/lists/', hide: X_TIMELINE, note: X_TIMELINE.join(', ') },
      { id: 'side', title: 'Trends and who to follow', hide: ['[data-testid="sidebarColumn"] section[role="region"]', '[data-testid="sidebarColumn"] aside', '[data-testid="news_sidebar"]', 'aside section:has(a[href^="/search?"])', 'aside section:has(a[href^="/i/trending/"])'] },
      { id: 'profiles', title: 'Profile timelines', off: true, path: '^/(?!home|explore|i/|search|messages|notifications|settings|compose|jobs)[^/]+(?:/(?:with_replies|media|likes|highlights))?/?(?:\\?|$)', hide: X_TIMELINE, note: X_TIMELINE.join(', ') },
    ],
  },
  {
    id: 'reddit', title: 'Reddit', hosts: ['www.reddit.com', 'old.reddit.com'],
    regions: [
      { id: 'home', title: 'Home, popular and all', path: '^/(?:(?:best|hot|new|top|rising|news|explore)/?|r/(?:popular|all)(?:/.*)?)?(?:\\?|$)', hide: ['shreddit-feed', 'body.listing-page #siteTable'], note: 'shreddit-feed, body.listing-page #siteTable' },
      { id: 'subs', title: 'Subreddit feeds', path: '^/r/(?!popular|all)[^/]+/?(?:(?:best|hot|new|top|rising)/?)?(?:\\?|$)', hide: ['shreddit-feed', 'body.listing-page #siteTable'], note: 'shreddit-feed, body.listing-page #siteTable' },
      { id: 'side', title: 'Popular communities', path: '^/(?:\\?|$|r/popular|r/all)', hide: ['#right-sidebar-container'] },
      { id: 'more', title: 'More posts beside a post', path: '^/r/[^/]+/comments/', hide: ['pdp-right-rail', 'shreddit-post-recommendations', 'shreddit-async-loader[bundlename="pdp_right_rail"]'] },
    ],
  },
  {
    id: 'facebook', title: 'Facebook', hosts: ['www.facebook.com', 'web.facebook.com', 'm.facebook.com'],
    regions: [
      { id: 'home', title: 'Home feed', path: '^/(?:home\\.php)?(?:\\?|$)', hide: ['[role="main"]'], note: '[role="main"]' },
      { id: 'groups', title: 'Groups feed', path: '^/groups/feed/?(?:\\?|$)', hide: ['[role="main"] [role="feed"]'], note: '[role="main"] [role="feed"]' },
      { id: 'reels', title: 'Reels after the first one', path: '^/reels?(?:/|$)', first: true, hide: ['[role="main"]'], note: '[role="main"]' },
      { id: 'watch', title: 'Video feed', path: '^/watch/?(?:\\?|$)', hide: ['#watch_feed'], note: '#watch_feed' },
    ],
  },
  {
    id: 'linkedin', title: 'LinkedIn', hosts: ['www.linkedin.com'],
    regions: [
      { id: 'home', title: 'Home feed', path: '^/feed(?:/(?:foryou|network))?/?(?:\\?|$)', hide: ['main .scaffold-finite-scroll', '[componentkey*="mainFeed"]', '[componentkey*="NetworkFeed"]'], note: 'main .scaffold-finite-scroll, [componentkey*="mainFeed"], [componentkey*="NetworkFeed"]' },
      { id: 'news', title: 'News in the sidebar', path: '^/feed', hide: ['#feed-news-module', 'aside [data-view-name="news-module"]'] },
    ],
  },
  {
    id: 'tiktok', title: 'TikTok', hosts: ['www.tiktok.com'],
    regions: [
      { id: 'home', title: 'For you, following and explore', path: '^/(?:(?:[a-z]{2}(?:-[A-Za-z]+)?/)?(?:foryou|following|explore|friends)?)/?(?:\\?|$)', hide: ['#main-content-homepage_hot', '#main-content-homepage_follow', '#main-content-explore_page', '[data-e2e="recommend-list-item-container"]'], note: '#main-content-homepage_hot, #main-content-homepage_follow, #main-content-explore_page' },
    ],
  },
  {
    id: 'gmail', title: 'Gmail', hosts: ['mail.google.com'],
    regions: [
      { id: 'inbox', title: 'Inbox list', path: '^/mail/u/\\d+/[^#]*(?:#inbox(?:/p\\d+)?)?$', hide: ['div[role="main"] table:has(tr.zA)'], note: 'div[role="main"] table:has(tr.zA)' },
    ],
  },
  {
    id: 'hackernews', title: 'Hacker News', hosts: ['news.ycombinator.com'],
    regions: [
      { id: 'home', title: 'Story lists', path: '^/(?:news|newest|front|best|ask|show)?(?:\\?|$)', hide: ['#bigbox > td > table'], note: '#bigbox > td > table' },
    ],
  },
];

export type SiteSettings = {
  /** Site ids the user added. Nothing runs anywhere else. */
  on: string[];
  custom: Site[];
  /** Region switches the user changed, keyed `site/region`. */
  regions: Record<string, boolean>;
  /** Parts the user picked by hand, keyed by site id. */
  picked: Record<string, Region[]>;
};

export const emptySites: SiteSettings = { on: [], custom: [], regions: {}, picked: {} };

export const allSites = (s: SiteSettings): Site[] => [...builtin, ...s.custom];

export const siteById = (s: SiteSettings, id: string): Site | undefined => allSites(s).find(site => site.id === id);

export const siteForHost = (s: SiteSettings, host: string): Site | undefined =>
  allSites(s).find(site => site.hosts.includes(host));

export const regionsOf = (s: SiteSettings, site: Site): Region[] => [...site.regions, ...(s.picked[site.id] ?? [])];

export const regionOn = (s: SiteSettings, site: Site, region: Region): boolean =>
  s.regions[`${site.id}/${region.id}`] ?? !region.off;

export const originsOf = (site: Site): string[] => site.hosts.map(h => `*://${h}/*`);

/** The hosts a typed address should cover, or null when it is not an address. */
export function hostsFor(input: string): string[] | null {
  let host: string;
  try {
    const url = new URL(input.includes('://') ? input.trim() : `https://${input.trim()}`);
    if (!/^https?:$/.test(url.protocol)) return null;
    host = url.hostname;
  } catch {
    return null;
  }
  if (!/^[a-z0-9-]+(?:\.[a-z0-9-]+)+$/.test(host)) return null;
  const bare = host.replace(/^www\./, '');
  return host !== bare || bare.split('.').length === 2 ? [bare, `www.${bare}`] : [host];
}
