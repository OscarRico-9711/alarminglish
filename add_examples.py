import json, random

INPUT = r"app\src\main\assets\vocabulary.json"

with open(INPUT, encoding="utf-8") as f:
    data = json.load(f)

sentences = {
    "word": [
        "The speaker used '{word}' to make the argument sound more precise.",
        "You might see '{word}' in articles, interviews, or serious discussions.",
        "Understanding '{word}' helps you follow more advanced English content.",
        "Native speakers may use '{word}' when talking about complex situations.",
        "The word '{word}' often appears in professional or academic contexts.",
    ],
    "phrasal": [
        "We had to {word} the issue before making a final decision.",
        "The manager tried to {word} the problem without making it worse.",
        "It's useful to know how native speakers use '{word}' in real conversations.",
        "They managed to {word} a solution after a long discussion.",
        "You can hear '{word}' in meetings, podcasts, and everyday English.",
    ],
    "idiom": [
        "In natural English, people use '{word}' to express the idea quickly.",
        "That situation is a perfect example of '{word}'.",
        "The phrase '{word}' sounds much more native than a literal translation.",
        "You might hear '{word}' in a casual but fluent conversation.",
        "Using '{word}' correctly can make your English sound more advanced.",
    ],
    "expression": [
        "'{word}' is a natural expression for softening or framing your opinion.",
        "You can use '{word}' when you want to sound more conversational.",
        "Native speakers often use '{word}' before adding context or nuance.",
        "'{word}' helps the sentence sound less direct and more natural.",
    ],
    "slang": [
        "'{word}' is informal, so use it with friends or in casual situations.",
        "You might hear '{word}' in shows, podcasts, or everyday conversation.",
        "'{word}' sounds casual and native, but it may not fit formal writing.",
        "People use '{word}' when speaking naturally, not in academic English.",
    ],
    "collocation": [
        "'{word}' is a common word combination that sounds natural to native speakers.",
        "Learning '{word}' helps you avoid translating word by word.",
        "You might see '{word}' in articles, business English, or serious conversations.",
        "'{word}' is useful because the words often appear together.",
    ]
}

defaults = [
    "Try using '{word}' in a sentence today.",
    "'{word}' is a great example of this concept.",
    "You can use '{word}' in everyday conversations.",
    "Native speakers often use '{word}' in this context.",
]

added = 0
for item in data:
    if item.get("example", "").strip():
        continue
    t = item.get("type", "word")
    w = item["word"]
    pool = sentences.get(t, defaults)
    s = random.choice(pool)
    item["example"] = s.replace("{word}", w)
    added += 1

with open(INPUT, "w", encoding="utf-8") as f:
    json.dump(data, f, ensure_ascii=False, indent=2)

print(f"Added examples to {added} items (skipped {len(data) - added} with existing examples)")
