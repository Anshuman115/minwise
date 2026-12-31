/** What a feed is on each site. Tested against path + query + hash, so single page apps can be told apart. */

/** X serves two layouts: timelines are a labelled section in both, with cells in one and list items in the other. */
const X_TIMELINE = ['main [data-testid="primaryColumn"] section[role="region"]', 'main section[aria-labelledby]:has(li[data-index])'];

export type Region = {
  id: string;
  title: string;
  /** What the note in its place says. Without it, "Your Reddit feed is closed" for a home feed, or the title. */
  says?: string;
  /** Regular expression for path + query + hash. Missing means every page of the site. */
  path?: string;
  /** Elements that go away. Each is its own rule, so one bad selector cannot break the others. */
  hide: string[];
  /** Goes away too: it floats over the place of the feed, and would cover the note there. */
  over?: string[];
  /** Disappears without a note in its place. */
  quiet?: boolean;
  /** The first item opened on purpose stays open. The next one is the feed. */
  first?: boolean;
  /** Off until the user turns it on. */
  off?: boolean;
};

export type Site = {
  id: string;
  title: string;
  hosts: string[];
  regions: Region[];
  custom?: boolean;
  /** What people open there on purpose, when it is not posts. */
  items?: string;
};

export const builtin: Site[] = [
  {
    id: 'youtube', title: 'YouTube', items: 'videos', hosts: ['www.youtube.com', 'm.youtube.com'],
    regions: [
      { id: 'home', title: 'Home feed', path: '^/(?:\\?|$)', hide: ['ytd-browse[page-subtype="home"] ytd-rich-grid-renderer', 'ytm-browse ytm-rich-grid-renderer'], over: ['#frosted-glass.with-chipbar'] },
      { id: 'shorts', title: 'Shorts', says: 'Shorts are closed', path: '^/shorts(?:/|$)', first: true, hide: ['ytd-shorts', 'ytm-shorts-video-sequence'] },
      { id: 'shelves', title: 'Shorts shelves and links', quiet: true, hide: ['ytd-rich-section-renderer:has(ytd-rich-shelf-renderer[is-shorts])', 'ytd-reel-shelf-renderer', 'grid-shelf-view-model:has(ytm-shorts-lockup-view-model)', 'ytd-guide-entry-renderer:has(a[title="Shorts"])', 'ytd-mini-guide-entry-renderer:has(a[href^="/shorts"])'] },
      { id: 'next', title: 'Suggested videos', quiet: true, path: '^/watch', hide: ['ytd-watch-next-secondary-results-renderer', '.ytp-endscreen-content', '.ytp-ce-element', '.ytp-fullscreen-grid', 'ytm-item-section-renderer[section-identifier="related-items"]'] },
      { id: 'explore', title: 'Trending and explore', says: 'Trending is closed', path: '^/(?:feed/(?:trending|explore)|gaming)', hide: ['ytd-browse:not([page-subtype="home"])'] },
      { id: 'subs', title: 'Subscriptions page', says: 'Your subscriptions are closed', off: true, path: '^/feed/subscriptions', hide: ['ytd-browse[page-subtype="subscriptions"] ytd-rich-grid-renderer', 'ytd-browse[page-subtype="subscriptions"] ytd-section-list-renderer'] },
      { id: 'sidebar', title: 'Subscriptions in the sidebar', off: true, quiet: true, hide: ['ytd-guide-section-renderer:has(a[href="/feed/subscriptions"])'] },
      { id: 'comments', title: 'Comments', off: true, quiet: true, path: '^/watch', hide: ['ytd-comments#comments'] },
    ],
  },
  {
    id: 'instagram', title: 'Instagram', hosts: ['www.instagram.com'],
    regions: [
      // Messages live on /direct, so the whole main area can go without knowing how posts are built.
      { id: 'home', title: 'Home feed', path: '^/(?:\\?|$)', hide: ['main'] },
      { id: 'reels', title: 'Reels', says: 'Reels are closed', path: '^/reels?(?:/|$)', first: true, hide: ['main'] },
      { id: 'explore', title: 'Explore', path: '^/explore/?(?:\\?|$)', hide: ['main'] },
      { id: 'links', title: 'Links to Reels and Explore', quiet: true, hide: ['a[href="/reels/"]', 'a[href="/explore/"]'] },
    ],
  },
  {
    id: 'x', title: 'X', hosts: ['x.com', 'twitter.com'],
    regions: [
      { id: 'home', title: 'Home timelines', path: '^/home', hide: X_TIMELINE },
      { id: 'explore', title: 'Explore and trending', says: 'Explore is closed', path: '^/explore', hide: X_TIMELINE },
      { id: 'lists', title: 'Lists', says: 'This list is closed', path: '^/i/lists/', hide: X_TIMELINE },
      { id: 'side', title: 'Trends and who to follow', quiet: true, hide: ['[data-testid="sidebarColumn"] section[role="region"]', '[data-testid="sidebarColumn"] aside', '[data-testid="news_sidebar"]', 'aside section:has(a[href^="/search?"])', 'aside section:has(a[href^="/i/trending/"])'] },
      { id: 'profiles', title: 'Profile timelines', says: 'This profile is closed', off: true, path: '^/(?!home|explore|i/|search|messages|notifications|settings|compose|jobs)[^/]+(?:/(?:with_replies|media|likes|highlights))?/?(?:\\?|$)', hide: X_TIMELINE },
    ],
  },
  {
    id: 'reddit', title: 'Reddit', hosts: ['www.reddit.com', 'old.reddit.com'],
    regions: [
      { id: 'home', title: 'Home, popular and all', path: '^/(?:(?:best|hot|new|top|rising|news|explore)/?|r/(?:popular|all)(?:/.*)?)?(?:\\?|$)', hide: ['shreddit-feed', 'body.listing-page #siteTable'] },
      { id: 'subs', title: 'Subreddit feeds', says: 'This subreddit is closed', path: '^/r/(?!popular|all)[^/]+/?(?:(?:best|hot|new|top|rising)/?)?(?:\\?|$)', hide: ['shreddit-feed', 'body.listing-page #siteTable'] },
      { id: 'side', title: 'Popular communities', quiet: true, path: '^/(?:\\?|$|r/popular|r/all)', hide: ['#right-sidebar-container'] },
      { id: 'more', title: 'More posts beside a post', quiet: true, path: '^/r/[^/]+/comments/', hide: ['pdp-right-rail', 'shreddit-post-recommendations', 'shreddit-async-loader[bundlename="pdp_right_rail"]'] },
    ],
  },
  {
    id: 'facebook', title: 'Facebook', hosts: ['www.facebook.com', 'web.facebook.com', 'm.facebook.com'],
    regions: [
      { id: 'home', title: 'Home feed', path: '^/(?:home\\.php)?(?:\\?|$)', hide: ['[role="main"]'] },
      { id: 'groups', title: 'Groups feed', says: 'Your groups feed is closed', path: '^/groups/feed/?(?:\\?|$)', hide: ['[role="main"] [role="feed"]'] },
      { id: 'reels', title: 'Reels', says: 'Reels are closed', path: '^/reels?(?:/|$)', first: true, hide: ['[role="main"]'] },
      { id: 'watch', title: 'Video feed', says: 'The video feed is closed', path: '^/watch/?(?:\\?|$)', hide: ['#watch_feed'] },
    ],
  },
  {
    id: 'linkedin', title: 'LinkedIn', hosts: ['www.linkedin.com'],
    regions: [
      { id: 'home', title: 'Home feed', path: '^/feed(?:/(?:foryou|network))?/?(?:\\?|$)', hide: ['main .scaffold-finite-scroll', '[componentkey*="mainFeed"]', '[componentkey*="NetworkFeed"]'] },
      { id: 'news', title: 'News in the sidebar', quiet: true, path: '^/feed', hide: ['#feed-news-module', 'aside [data-view-name="news-module"]'] },
    ],
  },
  {
    id: 'tiktok', title: 'TikTok', items: 'videos', hosts: ['www.tiktok.com'],
    regions: [
      { id: 'home', title: 'For you, following and explore', path: '^/(?:(?:[a-z]{2}(?:-[A-Za-z]+)?/)?(?:foryou|following|explore|friends)?)/?(?:\\?|$)', hide: ['#main-content-homepage_hot', '#main-content-homepage_follow', '#main-content-explore_page', '[data-e2e="recommend-list-item-container"]'] },
    ],
  },
  {
    id: 'gmail', title: 'Gmail', items: 'mail', hosts: ['mail.google.com'],
    regions: [
      { id: 'inbox', title: 'Inbox list', says: 'Your inbox is closed', path: '^/mail/u/\\d+/[^#]*(?:#inbox(?:/p\\d+)?)?$', hide: ['div[role="main"] table:has(tr.zA)'] },
    ],
  },
  {
    id: 'hackernews', title: 'Hacker News', items: 'stories', hosts: ['news.ycombinator.com'],
    regions: [
      { id: 'home', title: 'Story lists', says: 'The story lists are closed', path: '^/(?:news|newest|front|best|ask|show)?(?:\\?|$)', hide: ['#bigbox > td > table'] },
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

export const sitesOn = (s: SiteSettings): Site[] => allSites(s).filter(site => s.on.includes(site.id));

export const siteById = (s: SiteSettings, id: string): Site | undefined => allSites(s).find(site => site.id === id);

export const siteForHost = (s: SiteSettings, host: string): Site | undefined =>
  allSites(s).find(site => site.hosts.includes(host));

export const regionsOf = (s: SiteSettings, site: Site): Region[] => [...site.regions, ...(s.picked[site.id] ?? [])];

export const regionName = (r: Region): string => (r.first ? `${r.title} after the first one` : r.title);

const switchKey = (site: Site, region: Region) => `${site.id}/${region.id}`;
export const regionOn = (s: SiteSettings, site: Site, region: Region): boolean => s.regions[switchKey(site, region)] ?? !region.off;

export const originsOf = (site: Site): string[] => site.hosts.map(h => `*://${h}/*`);

export function siteAt(s: SiteSettings, address: string): Site | null {
  const hosts = hostsFor(address);
  if (!hosts) return null;
  const [id] = hosts;
  return allSites(s).find(site => site.hosts.some(h => hosts.includes(h))) ?? { id, title: id, hosts, regions: [], custom: true };
}

export const withSites = (s: SiteSettings, sites: Site[]): SiteSettings => ({
  ...s,
  on: [...new Set([...s.on, ...sites.map(x => x.id)])],
  custom: [...s.custom, ...sites.filter(x => x.custom && !s.custom.some(c => c.id === x.id))],
});

export const withoutSite = (s: SiteSettings, site: Site): SiteSettings => ({
  ...s, on: s.on.filter(id => id !== site.id), custom: s.custom.filter(c => c.id !== site.id),
});

export const withRegion = (s: SiteSettings, site: Site, region: Region, on: boolean): SiteSettings => ({
  ...s, regions: { ...s.regions, [switchKey(site, region)]: on },
});

const pickedOn = (s: SiteSettings, site: Site) => s.picked[site.id] ?? [];
export const isPicked = (s: SiteSettings, site: Site, region: Region): boolean => pickedOn(s, site).some(r => r.id === region.id);

/** Adds an item, or replaces the one with its id, so that trying again never adds it twice. */
export const withItem = <T extends { id: string }>(all: T[], item: T): T[] => [...all.filter(x => x.id !== item.id), item];

export const withPicked = (s: SiteSettings, site: Site, region: Region): SiteSettings => ({
  ...s, picked: { ...s.picked, [site.id]: withItem(pickedOn(s, site), region) },
});

export const withoutPicked = (s: SiteSettings, site: Site, region: Region): SiteSettings => ({
  ...s, picked: { ...s.picked, [site.id]: pickedOn(s, site).filter(r => r.id !== region.id) },
});

export const isHost = (host: string): boolean => /^[a-z0-9-]+(?:\.[a-z0-9-]+)+$/.test(host);

function hostsFor(input: string): [string, ...string[]] | null {
  let host: string;
  try {
    const url = new URL(input.includes('://') ? input.trim() : `https://${input.trim()}`);
    if (!/^https?:$/.test(url.protocol)) return null;
    host = url.hostname;
  } catch {
    return null;
  }
  if (!isHost(host)) return null;
  const bare = host.replace(/^www\./, '');
  return host !== bare || bare.split('.').length === 2 ? [bare, `www.${bare}`] : [host];
}
