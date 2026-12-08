#!/usr/bin/env python3
import json
import re
import sys
import urllib.request
from urllib.parse import urljoin, urlparse
from bs4 import BeautifulSoup
from recipe_scrapers import scrape_html

def parse_minutes(text):
    if not text:
        return None
    t = text.lower()
    hm = re.search(r'(\d+)\s*(?:hours?|hrs?|h\b)', t)
    mm = re.search(r'(\d+)\s*(?:minutes?|mins?|m\b)', t)
    total = (int(hm.group(1)) * 60 if hm else 0) + (int(mm.group(1)) if mm else 0)
    return total if total > 0 else None

def fallback_scrape_dom(html, url):
    soup = BeautifulSoup(html, "html.parser")
    host = urlparse(url).netloc.replace("www.", "").lower()
    h1 = soup.find("h1")
    title = h1.get_text(" ", strip=True) if h1 else ""
    og_img = soup.find("meta", property="og:image")
    image = urljoin(url, og_img["content"].strip()) if og_img and og_img.get("content") else None
    yields = None
    prep_time = None
    cook_time = None
    category = None
    ingredient_groups = []
    instruction_list = []

    if "maryberry.co.uk" in host:
        im_div = soup.select_one(".RecipeOverviewGrid .ImCellIm")
        if im_div and im_div.get("style"):
            m = re.search(r"url\(['\"]?([^'\")]+)['\"]?\)", im_div["style"])
            if m:
                image = urljoin(url, m.group(1))
        active_cats = [
            a.get_text(" ", strip=True)
            for a in soup.select(".CourseList a.Active")
            if a.get_text(strip=True)
        ]
        if active_cats:
            category = ", ".join(active_cats)
        for label in soup.select(".RecipeMeta .Label"):
            txt = label.get_text(" ", strip=True)
            if txt.lower().startswith("serves:"):
                yields = txt.split(":", 1)[1].strip() or txt
            elif txt.lower().startswith("cook time:"):
                cook_time = parse_minutes(txt)
            elif txt.lower().startswith("prep time:"):
                prep_time = parse_minutes(txt)
        ul = soup.select_one("ul.IngredientsList")
        if ul:
            cur_name, cur_items = None, []
            for li in ul.find_all("li", recursive=False):
                if "Heading" in (li.get("class") or []):
                    if cur_items:
                        ingredient_groups.append((cur_name, cur_items))
                        cur_items = []
                    cur_name = li.get_text(" ", strip=True)
                else:
                    val = li.get_text(" ", strip=True)
                    if val:
                        cur_items.append(val)
            if cur_items:
                ingredient_groups.append((cur_name, cur_items))
        for li in soup.select(".NumberedList li.Item"):
            divs = li.find_all("div", recursive=False)
            step_txt = divs[-1].get_text(" ", strip=True) if divs else li.get_text(" ", strip=True)
            if step_txt:
                instruction_list.append(step_txt)
    elif "paulhollywood.com" in host:
        article = soup.find("article") or soup.find("main") or soup
        ing_has_li = False
        check_ing = False
        for check_el in article.find_all(["h2", "h3", "li"]):
            c_low = check_el.get_text(" ", strip=True).lower()
            if check_el.name in ("h2", "h3"):
                if c_low == "ingredients":
                    check_ing = True
                    continue
                if c_low in ("method", "instructions") and check_ing:
                    break
            elif check_ing and check_el.name == "li":
                ing_has_li = True
                break
        mode, cur_name, cur_items = None, None, []
        for el in article.find_all(["h2", "h3", "h4", "p", "li"]):
            txt = el.get_text(" ", strip=True).lstrip("\ufeff").strip()
            if not txt:
                continue
            low = txt.lower()
            if el.name in ("h2", "h3"):
                if low == "ingredients":
                    mode = "ing"
                    continue
                if low in ("method", "instructions"):
                    if cur_items:
                        ingredient_groups.append((cur_name, cur_items))
                        cur_items = []
                    mode = "inst"
                    continue
                if mode is not None:
                    break
            elif mode is None and el.name in ("h4", "p") and len(txt) < 40:
                if any(k in low for k in ("serves", "makes", "slices", "rolls", "buns", "loaf", "loaves", "portions")):
                    yields = txt
            elif mode == "ing":
                if low.startswith("tags:") or low.startswith("taken from") or low.startswith("for more of paul"):
                    if cur_items:
                        ingredient_groups.append((cur_name, cur_items))
                        cur_items = []
                    mode = None
                    continue
                if ing_has_li:
                    if el.name in ("h4", "p") and el.find_parent("li") is None:
                        if cur_items:
                            ingredient_groups.append((cur_name, cur_items))
                            cur_items = []
                        cur_name = txt
                    elif el.name == "li":
                        cur_items.append(txt)
                else:
                    if el.name == "h4":
                        if cur_items:
                            ingredient_groups.append((cur_name, cur_items))
                            cur_items = []
                        cur_name = txt
                    elif el.name in ("p", "li") and not (el.name == "p" and el.find_parent("li") is not None):
                        cur_items.append(txt)
            elif mode == "inst":
                if any(low.startswith(p) for p in ("taken from", "photograph", "tags:", "find more recipes", "for more of paul")):
                    mode = None
                    continue
                if el.name == "li":
                    if not any(low == tag for tag in ("cakes", "pies", "bread", "breads", "baking", "biscuits", "desserts", "pastry", "christmas recipes", "paul hollywood", "paul hollywood recipes")):
                        instruction_list.append(txt)
                elif el.name == "p" and el.find_parent("li") is None:
                    instruction_list.append(txt)
        if cur_items:
            ingredient_groups.append((cur_name, cur_items))
    elif "prue-leith.com" in host:
        article = soup.find("article") or soup.find("main")
        if article:
            cat_el = article.select_one(".catergory, .category")
            if cat_el:
                category = cat_el.get_text(" ", strip=True)
            if category and any(non_food in category.lower() for non_food in ["fashion", "travel", "home & garden", "#trueprue", "books", "trueprue"]):
                article = None
        if article:
            for p in article.find_all(["p", "h3", "h4", "div"]):
                if p.find_parent(["ul", "ol"]):
                    continue
                txt = p.get_text(" ", strip=True)
                low = txt.lower()
                if "prep time" in low and not prep_time:
                    prep_time = parse_minutes(txt.split("cook time")[0] if "cook time" in low else txt)
                if "cook time" in low and not cook_time:
                    cook_time = parse_minutes(txt[txt.find("cook time"):])
                if (low.startswith("serves") or low.startswith("makes") or "serves:" in low or "makes:" in low) and not yields:
                    if len(txt) < 60:
                        yields = txt

            def is_quantity_line(t):
                s = t.strip()
                return bool(s and re.match(r"^(?:\d|[¼½¾⅓⅔⅛⅜⅝⅞]|pinch|large pinch|small pinch|handful|few|a few|juice|zest|a sprig|sprig|silver charms)", s, re.I))

            raw_elements = [el for el in article.find_all(["h2", "h3", "h4", "h5", "h6", "p", "ul", "ol"]) if el.find_parent(["ul", "ol"]) is None]
            elements = []
            for el in raw_elements:
                txt = el.get_text(" ", strip=True)
                if txt:
                    elements.append((el, txt, txt.lower().rstrip(":")))

            method_idx = None
            for idx, (el, txt, low) in enumerate(elements):
                if low in ["method", "instructions", "directions", "to make"] or low.startswith("method") or low.startswith("instructions"):
                    method_idx = idx
                    break
                if el.name == "ol":
                    method_idx = idx
                    break

            if method_idx is None:
                found_ings = False
                for idx, (el, txt, low) in enumerate(elements):
                    if is_quantity_line(txt):
                        found_ings = True
                    elif found_ings and el.name == "p" and len(txt) > 35 and not is_quantity_line(txt):
                        method_idx = idx
                        break

            if method_idx is not None:
                ing_start_idx = None
                for idx in range(method_idx):
                    el, txt, low = elements[idx]
                    if low in ["ingredients"] or low.startswith("ingredients") or re.match(r"^for\s+(?:the\s+)?[a-z\s]+$", low):
                        ing_start_idx = idx
                        break
                    if el.name == "ul":
                        ing_start_idx = idx
                        break
                    if el.name == "p" and is_quantity_line(txt):
                        ing_start_idx = idx
                        break

                if ing_start_idx is not None:
                    cur_name, cur_items = None, []
                    for idx in range(ing_start_idx, method_idx):
                        el, txt, low = elements[idx]
                        if low in ["ingredients"] or low.startswith("ingredients"):
                            continue
                        if low.startswith("for ") or re.match(r"^(?:for\s+[a-z\s]+|to\s+serve|topping|filling|base|icing|cake|dough):?$", low):
                            if cur_items:
                                ingredient_groups.append((cur_name, cur_items))
                                cur_items = []
                            cur_name = txt.rstrip(":")
                            continue
                        if el.name == "ul":
                            items = [li.get_text(" ", strip=True) for li in el.find_all("li", recursive=False) if li.get_text(strip=True)]
                            cur_items.extend(items)
                        elif el.name == "p":
                            p_lines = [line.strip() for line in el.get_text("\n", strip=True).splitlines() if line.strip()]
                            for p_line in p_lines:
                                is_subgroup = (el.find(["strong", "b", "em", "h4", "h5"]) and len(p_line) < 40) or (len(p_line) < 30 and not is_quantity_line(p_line))
                                if is_subgroup and not is_quantity_line(p_line):
                                    if cur_items:
                                        ingredient_groups.append((cur_name, cur_items))
                                        cur_items = []
                                    cur_name = p_line.rstrip(":")
                                else:
                                    cur_items.append(p_line)
                    if cur_items:
                        ingredient_groups.append((cur_name, cur_items))

                    for idx in range(method_idx, len(elements)):
                        el, txt, low = elements[idx]
                        if low in ["method", "instructions", "directions", "to make"] or low.startswith("method") or low.startswith("instructions"):
                            continue
                        if any(low.startswith(p) for p in ["tip:", "tips:", "taken from", "tags:", "photograph", "this cake will keep", "you might also like"]):
                            break
                        if el.name in ["ol", "ul"]:
                            steps = [li.get_text(" ", strip=True) for li in el.find_all("li", recursive=False) if li.get_text(strip=True)]
                            instruction_list.extend(steps)
                        elif el.name == "p":
                            if len(txt) > 20 and not (el.find("strong") and len(txt) < 40):
                                instruction_list.append(txt)

    if not ingredient_groups:
        return None
    total_time = ((prep_time or 0) + (cook_time or 0)) or None
    return {
        "title": title or "Untitled Recipe",
        "ingredient_groups": [
            {"name": (n or ""), "ingredients": lst}
            for (n, lst) in ingredient_groups
        ],
        "instruction_list": instruction_list,
        "instructions": "\n".join(instruction_list).strip(),
        "total_time": total_time,
        "prep_time": prep_time,
        "cook_time": cook_time,
        "yields": yields,
        "image": image,
        "nutrients": {},
        "language": "en",
        "cuisine": None,
        "category": category,
        "links": {"canonical": url},
        "source_url": url
    }

url = sys.argv[1]
try:
    req = urllib.request.Request(url, headers={
        "User-Agent": "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36"
    })
    html = urllib.request.urlopen(req, timeout=30).read().decode("utf-8")
    html = re.sub(
        r'<script[^>]*type=["\x27]application/ld\+json["\x27][^>]*>\s*</script>',
        "",
        html,
    )
    try:
        s = scrape_html(html, org_url=url, supported_only=False)
    except Exception:
        fallback_payload = fallback_scrape_dom(html, url)
        if fallback_payload is not None:
            print(json.dumps(fallback_payload, ensure_ascii=False))
            raise SystemExit(0)
        host_check = urlparse(url).netloc.replace("www.", "").lower()
        if any(known in host_check for known in ("maryberry.co.uk", "paulhollywood.com", "prue-leith.com")):
            print("__SCRAPE_NO_DATA__:not a recipe page or missing recipe details")
            raise SystemExit(0)
        raise

    def safe(name, default=None):
        fn = getattr(s, name, None)
        if not callable(fn):
            return default
        try:
            value = fn()
            if value in (None, ""):
                return default
            return value
        except Exception:
            return default

    title = (safe("title", "") or "").strip()
    title_missing = not title

    def extract_jamie_oliver_groups(soup):
        ing_div = soup.select_one(".ingredients-rich-text")
        if not ing_div:
            return None
        groups, cur_name, cur_items = [], None, []
        for p in ing_div.find_all("p"):
            txt = p.get_text(" ", strip=True)
            if not txt:
                continue
            strong = p.find("strong")
            is_heading = (
                "type-h5" in p.get("class", [])
                or (strong and strong.get_text(strip=True) == txt)
                or (txt.isupper() and not any(c.isdigit() for c in txt))
            )
            if is_heading:
                if cur_items or cur_name:
                    groups.append((cur_name, cur_items))
                    cur_items = []
                cur_name = txt
            else:
                cur_items.append(txt)
        if cur_items or cur_name:
            groups.append((cur_name, cur_items))
        return groups if len(groups) > 1 or (len(groups) == 1 and groups[0][0]) else None

    ingredient_groups = safe("ingredient_groups")
    if "jamieoliver.com" in url.lower():
        page_soup = getattr(s, "soup", None) or BeautifulSoup(html, "html.parser")
        jo_groups = extract_jamie_oliver_groups(page_soup)
        if jo_groups:
            ingredient_groups = jo_groups
    ingredients = safe("ingredients", []) or []
    if ingredient_groups is None:
        ingredient_groups = [(None, ingredients)]
    else:
        # Normalize to list of (name, [ingredients]) and filter blanks.
        # If the recipe provides no grouped ingredients, fall back to the
        # flat ingredients list so we still consider it valid.
        normalized = []
        try:
            for g in ingredient_groups:
                if isinstance(g, (list, tuple)) and len(g) == 2:
                    name, items = g
                elif isinstance(g, dict):
                    name = g.get("name")
                    items = g.get("ingredients")
                elif hasattr(g, "purpose") and hasattr(g, "ingredients"):
                    name = g.purpose
                    items = g.ingredients
                else:
                    name, items = None, g

                if items is None:
                    items = []
                items = [str(x).strip() for x in items if str(x).strip()]
                if not items:
                    continue
                normalized.append((name, items))
        except Exception:
            normalized = [(None, [str(x).strip() for x in ingredients if str(x).strip()])]
        if not normalized and ingredients:
            normalized = [(None, [str(x).strip() for x in ingredients if str(x).strip()])]
        ingredient_groups = normalized

    if title_missing and ingredient_groups:
        title = "Untitled Recipe"
        print("__SCRAPE_NOTE__:missing title, using fallback title")

    instruction_list = safe("instruction_list")
    if instruction_list is None:
        raw_instructions = (safe("instructions", "") or "").strip()
        instruction_list = [x.strip() for x in raw_instructions.split("\n") if x.strip()]
    else:
        instruction_list = [str(x).strip() for x in instruction_list if str(x).strip()]

    instructions = (safe("instructions", "") or "").strip()
    if not instructions:
        instructions = "\n".join(instruction_list).strip()

    cuisine = safe("cuisine")
    category = safe("category")
    raw_dietary = safe("dietary_restrictions", []) or []
    if isinstance(raw_dietary, str):
        dietary_restrictions = [x.strip() for x in raw_dietary.split(",") if x.strip()]
    else:
        dietary_restrictions = [str(x).strip() for x in raw_dietary if str(x).strip()]
    raw_keywords = safe("keywords", []) or []
    if isinstance(raw_keywords, str):
        keywords = [x.strip() for x in raw_keywords.split(",") if x.strip()]
    else:
        keywords = [str(x).strip() for x in raw_keywords if str(x).strip()]

    if not ingredient_groups:
        print("__SCRAPE_NO_DATA__:missing ingredients")
        raise SystemExit(0)

    payload = {
        "title": title,
        "ingredient_groups": [
            {"name": (n or ""), "ingredients": lst}
            for (n, lst) in ingredient_groups
        ],
        "instruction_list": instruction_list,
        "instructions": instructions,
        "total_time": safe("total_time"),
        "prep_time": safe("prep_time"),
        "cook_time": safe("cook_time"),
        "yields": safe("yields"),
        "image": safe("image"),
        "nutrients": safe("nutrients", {}) or {},
        "language": safe("language", "en"),
        "cuisine": cuisine,
        "category": category,
        "dietary_restrictions": dietary_restrictions,
        "keywords": keywords,
        "links": {"canonical": safe("canonical_url") or url},
        "source_url": url
    }
    print(json.dumps(payload, ensure_ascii=False))
except Exception as exc:
    print(f"__SCRAPE_ERROR__:{type(exc).__name__}:{exc}")
    raise SystemExit(2)
