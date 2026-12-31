import os

dico_trad = {
    "à":"a",
    "â":"a",
    "ä":"a",
    "é":"e",
    "ê":"e",
    "è":"e",
    "ë":"e",
    "î":"i",
    "ï":"i",
    "ô":"o",
    "ö":"o",
    "û":"u",
    "ü":"u",
    "ù":"u",
    "ç": "c",
    "œ":"oe",
    "-":""
}


def clean_word(word):
    new_word = []
    for i in range(len(word)):
        new_word.append(dico_trad[word[i]])
    return "".join(new_word)

HERE = os.path.dirname(os.path.abspath(__file__))
OUT_WORDS = os.path.join(HERE, "..", "..", "app", "src", "main", "assets", "OUT_WORDS.txt")


def main():
    common_letters = "azertyuiopqsdfghjklmwxcvbn"

    for i in common_letters:
        dico_trad[i] = i
        dico_trad[chr(ord(i)-32)] = i

    print(dico_trad)

    liste_mots = create_lists(os.path.join(HERE, "liste.txt"))
    write_list(liste_mots)

def create_lists(in_file):
    liste_mots_prev = open(in_file, encoding="utf-8")
    liste_mots_next = set()
    for i,line in enumerate(liste_mots_prev):
        mot = line.split()[0]
        mot = clean_word(mot)
        liste_mots_next.add(mot)
    liste_mots_prev.close()

    # The app looks words and prefixes up by binary search: the list must be sorted.
    return sorted(liste_mots_next)

def write_list(liste_mots):
    with open(OUT_WORDS, "w", newline="\n") as out_file:
        out_file.write("\n".join(liste_mots))

if __name__ == "__main__":
    main()
