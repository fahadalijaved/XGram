/*
 * This file is a part of XGram, a fork of Telegram X
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */
package com.fahadali.xgram.chats;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The words of one language that {@link XgramTidyRules} goes by. English, Urdu and Roman Urdu are one, because they are
 * spoken in one sentence. What goes in here: a word that is right in some sentence said twice, or that means something
 * besides taking back what was said, stays out. In Persian "نه" is "no" and "nine", and "به به" is "wow".
 */
final class XgramTidyLanguage {
  final String code;

  /** Common here, and not a word of the other languages: they say which language it is. */
  private Set<String> signs = none();
  /** Letters it has none of; a line with one of them is in a language written alike. */
  private String foreign = "";

  /** Nobody says them twice on purpose; unlike "very very" and "no no". */
  Set<String> small = none();
  /** These only where a sentence or a part of it begins; elsewhere the second one may begin the next: "Das weiß ich ich war da". */
  Set<String> early = none();
  /** What follows two of [early] that belong together. */
  String meant = "";
  /** Of more than one word only those that begin with one of these, and a sentence: "ich will, ich will nach Hause", not "la crème de la crème". Ours: any. */
  Set<String> starts = none();
  /** Of these also with a comma in between: "I, I think". */
  Set<String> stammered = none();
  Set<String> ums = none();

  /** Somebody corrects what they just said. */
  String[][] corrections = {};
  /** They may do so with these: when they stand between two commas, and what follows is of the same kind as what was before. */
  String[][] maybe = {};
  /** Between two of a kind these need no commas. */
  String[][] clear = {};
  /** These neither, when the word before it is said again too: "a las cinco no espera a las seis". */
  String[][] again = {};
  /** And these need one before them. */
  String[][] rather = {};
  Set<String> no = none(), yes = none();
  /** "I can't come today, sorry, tomorrow works": with one of these before it, it needn't be a correction. */
  private Set<String> nots = none();

  /** Of one kind: a word of these in the place of another one is a correction. The first are numbers. */
  List<Set<String>> kinds = Collections.singletonList(none());

  Set<String> newLine = none(), newParagraph = none(), scratch = none();

  /** A pause for thought after these: the speech engine ends a sentence there, and the speaker doesn't. */
  Set<String> goOn = none();
  /** They have their capital letter only from the sentence that wasn't one. Any other word may be a name. */
  Set<String> noNames = none();

  private XgramTidyLanguage (String code) {
    this.code = code;
  }

  private static Set<String> none () {
    return Collections.emptySet();
  }

  private static Set<String> set (String words) {
    return new HashSet<>(Arrays.asList(words.split(" ")));
  }

  /** Of more than one word, with | in between. */
  private static Set<String> phrases (String list) {
    return new HashSet<>(Arrays.asList(list.split("\\|")));
  }

  private static String[][] markers (String list) {
    final String[] all = list.split("\\|");
    Arrays.sort(all, (a, b) -> b.split(" ").length - a.split(" ").length); // the longest first
    final String[][] markers = new String[all.length][];
    for (int i = 0; i < all.length; i++) {
      markers[i] = all[i].split(" ");
    }
    return markers;
  }

  boolean isOurs () {
    return this == OURS;
  }

  /** "bu yüzden" is "that's why", "dünya" the world, "onu" him. */
  private static final Set<String> NOT_NUMBERS = set("yüzden yüzü yüze dünya dünyada onu ona onda ondan biri birden bire altına altını");

  /** "saat beşte, hayır, altıda": what a word is without its ending. */
  private String plain (String word) {
    if (!code.equals("tr") || NOT_NUMBERS.contains(word)) {
      return word;
    }
    for (Set<String> kind : kinds) {
      for (String one : kind) {
        if (word.length() > one.length() && word.startsWith(one) && word.substring(one.length()).matches("['’]?([yns]?[eaıiuü]|[dt][ea]n?)")) {
          return one;
        }
      }
    }
    return word;
  }

  boolean isNot (String word) {
    if (nots.contains(word)) {
      return true;
    }
    switch (code) {
      case "ur":
        return word.endsWith("n't");
      case "de":
        return word.startsWith("kein");
      case "ar":
        return word.matches("م.{2,}ش"); // "مقدرش"
      case "fr":
        return word.startsWith("n'");
      case "tr":
        return word.startsWith("değil") || (!word.startsWith("tamam") && word.matches(".*(m[ıiuü]yor|m[ae]z|[ae]m[ae]m|m[ae]d[ıi]).*"));
      case "fa":
        return word.matches("(نمی|نتون|نشد|نبود|نرفت|نیومد|نکرد|غیرممکن).*");
    }
    return false;
  }

  private static final Pattern TIME = Pattern.compile("\\p{Nd}[:.,/٫-]\\p{Nd}");

  /** They leave open what is said anew: "half past five, no, six", "mille deux cents, non, trois cents". */
  private static final Set<String> PARTS = set("halb viertel half past setengah saadhe sadhe sarhe sawa paune ساڑھے سوا پونے " +
    "thousand hundred tausend hundert mille mil cien ciento cento bin yüz ribu seribu тысяча тысячи тысяч ألف الف مئة هزار hazaar hazar sau ہزار سو");

  /** "thirty five", "fünf Uhr dreißig", "heute Morgen": [word] is only the last part of it. */
  boolean isPart (String beforeThat, String before, String word) {
    final boolean isNumber = isNumber(word);
    if (isNumber(before) && (isNumber || kinds.get(1).contains(plain(word)))) { // "پنج شنبه"
      return true;
    }
    if (isNumber && !before.isEmpty() && (isNumber(beforeThat) || PARTS.contains(before))) {
      return true;
    }
    if (code.equals("de") && word.equals("morgen")) {
      for (Set<String> kind : kinds) {
        if (kind.contains(before)) {
          return true;
        }
      }
    }
    return before.equals(word) || isSameKind(before, word) || (code.equals("es") && word.equals("mañana") && (before.equals("esta") || before.equals("la") || before.equals("cada")));
  }

  boolean isSameKind (String a, String b) {
    if (a.equals(b)) {
      return false;
    }
    if (isNumber(a) && isNumber(b)) {
      return TIME.matcher(a).find() == TIME.matcher(b).find(); // "um 17:30, nein, 45"
    }
    final String x = plain(a), y = plain(b);
    for (Set<String> kind : kinds) {
      if (kind.contains(x) && kind.contains(y)) {
        return !x.equals(y);
      }
    }
    return false;
  }

  boolean isNumber (String word) {
    return !word.isEmpty() && Character.isDigit(word.charAt(0)) || kinds.get(0).contains(word);
  }

  String capital (String word) {
    if (word.isEmpty()) {
      return word;
    }
    return (code.equals("tr") && word.charAt(0) == 'i' ? "İ" : word.substring(0, 1).toUpperCase(Locale.ROOT)) + word.substring(1);
  }

  /** How many words say that it is this language; 0: it isn't. */
  private int signsIn (List<String> words) {
    int signs = 0, all = 0;
    for (String word : words) {
      if (word.isEmpty()) {
        continue;
      }
      for (int i = 0; i < foreign.length(); i++) {
        if (word.indexOf(foreign.charAt(i)) != -1) {
          return 0;
        }
      }
      all++;
      if (isSign(word)) {
        signs++;
      }
    }
    // English and Urdu are asked for with less, as before
    return signs * 8 < all || (!isOurs() && signs == 1 && all > 4) ? 0 : signs;
  }

  boolean isSign (String word) {
    if (signs.contains(word)) {
      return true;
    }
    switch (code) {
      case "ru":
        return word.indexOf('ы') != -1 || word.indexOf('э') != -1 || word.indexOf('ё') != -1;
      case "ur":
        return word.indexOf('ے') != -1 || word.indexOf('ں') != -1 || word.indexOf('ہ') != -1;
      case "ar":
        return word.indexOf('ة') != -1 || word.indexOf('ى') != -1 || (word.startsWith("ال") && word.length() > 4);
    }
    return false;
  }

  private Set<String> hints;

  boolean isHint (String word) {
    if (hints == null) {
      final Set<String> all = new HashSet<>();
      for (Set<String> some : Arrays.asList(small, early, starts, goOn, noNames, no, yes)) {
        all.addAll(some);
      }
      for (Set<String> some : kinds) {
        all.addAll(some);
      }
      for (Set<String> some : Arrays.asList(newLine, newParagraph, scratch)) {
        for (String phrase : some) {
          all.addAll(Arrays.asList(phrase.split(" ")));
        }
      }
      for (String[][] some : Arrays.asList(corrections, maybe)) {
        for (String[] phrase : some) {
          all.addAll(Arrays.asList(phrase));
        }
      }
      hints = all;
    }
    return hints.contains(word) || isSign(word);
  }

  /** Its small words count too: enough when it can only be one of a few. */
  private int hintsIn (List<String> words) {
    int hints = 0;
    for (String word : words) {
      for (int i = 0; i < foreign.length(); i++) {
        if (word.indexOf(foreign.charAt(i)) != -1) {
          return 0;
        }
      }
      if (!word.isEmpty() && isHint(word)) {
        hints++;
      }
    }
    return hints;
  }

  /**
   * The language of these words, in small letters. null: none of these, or it can't be told.
   * @param isOneOf it is surely one of these
   */
  static XgramTidyLanguage of (List<String> words, List<XgramTidyLanguage> among, boolean isOneOf) {
    final XgramTidyLanguage found = of(words, among);
    if (found != null || !isOneOf) {
      return found;
    }
    XgramTidyLanguage best = null;
    int most = 0;
    for (XgramTidyLanguage one : among) {
      final int hints = one.hintsIn(words);
      if (hints >= most) {
        best = hints > most ? one : null;
        most = hints;
      }
    }
    return best;
  }

  private static XgramTidyLanguage of (List<String> words, List<XgramTidyLanguage> among) {
    XgramTidyLanguage best = null;
    int most = 0;
    boolean isEven = false;
    for (XgramTidyLanguage one : among) {
      final int signs = one.signsIn(words);
      if (signs > most) {
        most = signs;
        best = one;
        isEven = false;
      } else if (signs > 0 && signs == most) {
        isEven = true;
      }
    }
    return isEven && !best.isOurs() ? null : best;
  }

  /** The ones for these languages ("en", "de"); all of them when there are none. */
  static List<XgramTidyLanguage> among (List<String> codes) {
    if (codes.isEmpty()) {
      return ALL;
    }
    final List<XgramTidyLanguage> among = new ArrayList<>();
    for (XgramTidyLanguage one : ALL) {
      if (one.isOurs() ? codes.contains("en") || codes.contains("ur") || codes.contains("hi") : codes.contains(one.code) || (one.code.equals("id") && codes.contains("ms"))) {
        among.add(one);
      }
    }
    return among;
  }

  boolean has (String language) {
    return isOurs() ? language.equals("en") || language.equals("ur") || language.equals("hi") : code.equals(language) || (code.equals("id") && language.equals("ms"));
  }

  /** English, Urdu and Roman Urdu, also in one sentence. */
  static final XgramTidyLanguage OURS = new XgramTidyLanguage("ur");

  static {
    final XgramTidyLanguage it = OURS;
    it.signs = set("the and are you that this with what i'm it's don't can't yes tomorrow today wait think know they there about would because five six " +
      "hain nahi aur kya hoon bhi raha rahi rahe acha theek yaar bhai abhi mujhe aap lekin baje");
    it.small = set("i the a an to of and but we he she they my your his their our if because i'm " +
      "main ke ki ka ko se ne aur hum tum aap wo woh ye yeh lekin agar mera meri mere " +
      "کے کی کا کو سے نے اور ہم تم آپ وہ یہ لیکن اگر میرا میری میرے");
    it.nots = set("not no never cannot cant dont wont nahi mat نہیں مت without impossible unable nahin nai");
    it.yes = set("yes yeah yep haan han ji ہاں جی");
    it.stammered = set("i the a"); // of the others that may be two parts of a sentence: "if you want to, to be honest"
    it.corrections = markers("no wait|wait no|sorry i mean|no i mean|i mean no|i mean|wait i mean|nahi ruko|nahi wait|wait nahi|نہیں رکو");
    it.maybe = markers("no no|no|wait|sorry|nahi nahi|nahi|نہیں نہیں|نہیں|سوری|no sorry|sorry no|nahi sorry|sorry nahi|نہیں سوری|سوری نہیں");
    it.clear = markers("no no|nahi|نہیں|nahi nahi|نہیں نہیں|no sorry|sorry no|nahi sorry|sorry nahi|نہیں سوری|سوری نہیں");
    it.again = markers("no"); // "at 5 no at 6"
    it.no = set("no nahi نہیں");
    it.kinds = Arrays.asList(
      set("one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen twenty thirty forty fifty sixty teen chaar char paanch panch chay chhe chhay saat aath nau das gyarah barah ایک دو تین چار پانچ چھ سات آٹھ نو دس گیارہ بارہ"),
      set("monday tuesday wednesday thursday friday saturday sunday peer mangal budh jumerat juma jumma hafta itwar پیر منگل بدھ جمعرات جمعہ ہفتہ اتوار"),
      set("january february march april june july august september october november december"),
      set("today tomorrow yesterday tonight aaj kal parson آج کل پرسوں")
    );
    it.newLine = phrases("new line|newline|next line|nayi line|nai line|agli line|نئی لائن|اگلی لائن");
    it.newParagraph = phrases("new paragraph|next paragraph|naya paragraph|نیا پیراگراف");
    it.scratch = phrases("scratch that|strike that");
    it.goOn = set("and but or because if the aur lekin magar kyunke agar jo ke اور لیکن مگر کیونکہ اگر جو کہ");
    it.noNames = set("so then when even all what how after before there here some many most more just not also now you there's that's it's " +
      "kuch sab phir jab tab ab kya kaise bilkul yahan wahan nahi haan mujhe hamara hamari");
  }

  private static final XgramTidyLanguage GERMAN = new XgramTidyLanguage("de"), FRENCH = new XgramTidyLanguage("fr"), SPANISH = new XgramTidyLanguage("es"),
    PORTUGUESE = new XgramTidyLanguage("pt"), ITALIAN = new XgramTidyLanguage("it"), TURKISH = new XgramTidyLanguage("tr"),
    INDONESIAN = new XgramTidyLanguage("id"), RUSSIAN = new XgramTidyLanguage("ru"), ARABIC = new XgramTidyLanguage("ar"), PERSIAN = new XgramTidyLanguage("fa");

  static {
    final XgramTidyLanguage it = GERMAN;
    it.signs = set("ich ist sie nicht zu und ein hat ihr wir eine auf sich mir dass habe sind haben mich von einen für wenn kann noch sein aus hast wird nach dich sehr" +
      " meine daß aber nur schon mehr immer etwas diese einem auch keine ihn euch weiß heute bei zum warum nichts über ihm bist seine gut tun bitte einer" +
      " wurde ihre können werde oder dieses hatte muss machen gibt viele gehen dieser wer gesagt habt würde kein jetzt doch zur deine möchte wieder einmal" +
      " geht müssen hätte wirklich ohne sehen sagte wissen kannst kommen zwei kommt gesehen essen lassen gerade wäre sprechen meinen helfen besser gemacht" +
      " durch drei soll ins gestern dann selbst wann glaube denn keinen wollte oft seinen wollen ob eines willst diesen meiner diesem einfach seiner dir beim" +
      " nein danke fünf uhr");
    // Not "die die" ("Leute, die die kennen"), "das das", "sie sie", "zu zu", "in in", "ist ist"
    it.small = set("für dass weil wenn aber ob");
    it.early = set("ich wir er ein eine einen einem mein meine meinen mit nach bei"); // "Das weiß ich, ich ...", "Hör auf auf dem Handy", "von von der Leyen"
    it.nots = set("nicht nie niemals nichts kaum unmöglich ohne");
    it.yes = set("ja jo doch");
    it.starts = set("ich wir er man das es");
    it.stammered = set("ich");
    it.ums = set("ähh ähhh ääh öh öhh ehm ehmm");
    it.corrections = markers("nein warte|warte nein|nein moment|moment nein|nee warte|warte nee|nee moment|nein quatsch|quatsch nein|nein halt|halt nein|nein stopp|stopp nein");
    it.maybe = markers("nein nein|nein|nee nee|nee|warte|moment|sorry|entschuldigung|quatsch|halt|stopp|ich meine|ich meinte|nein ich meine|ach nein|ach nee|besser gesagt|nein doch|nein sorry|sorry nein|nein entschuldigung|entschuldigung nein|nee sorry|sorry nee");
    it.clear = markers("nein nein|nee nee|besser gesagt|ach nein|ach nee|quatsch|nein sorry|sorry nein|nein entschuldigung|entschuldigung nein|nee sorry|sorry nee");
    it.again = markers("nein|nee"); // "um fünf nein um sechs"; not in Spanish, Italian, Portuguese, where it is "not" too
    it.no = set("nein nee");
    it.kinds = Arrays.asList(
      set("eins zwei drei vier fünf sechs sieben acht neun zehn elf zwölf fünfzehn zwanzig dreißig vierzig fünfzig sechzig hundert"),
      set("montag dienstag mittwoch donnerstag freitag samstag sonnabend sonntag"),
      set("januar februar märz april mai juni juli august september oktober november dezember"),
      set("heute morgen gestern übermorgen vorgestern")
    );
    it.newLine = phrases("neue zeile|nächste zeile");
    it.newParagraph = phrases("neuer absatz|nächster absatz");
    it.scratch = phrases("letzten satz löschen|den letzten satz löschen|letzten satz streichen");
    it.goOn = set("und aber weil wenn dass");
    it.noNames = set("dann so auch nur noch jetzt es das die der den dem ein eine man wie was wo da hier heute vielleicht eigentlich dort diese dieser dieses alle alles jeder");
  }

  static {
    final XgramTidyLanguage it = FRENCH;
    it.signs = set("pas est vous une nous elle pour dans c'est j'ai plus suis sont avec ils tout mon sur faire fait ça cette qu'il était n'est très comme été elles votre" +
      " être pourquoi tous beaucoup où cela quand veux s'est ton rien deux est-ce n'a toujours chose encore peut leur ici n'ai maison toi peu peux aux avons" +
      " même aussi m'a avait monde personne quelque sais besoin vie notre avez vraiment trop sans s'il voir parler ces vu sommes fois aujourd'hui enfants" +
      " travail qu'elle faut jour d'une voiture maintenant as-tu déjà avoir êtes n'y avant quoi avez-vous père chez après soit toute veut c'était toutes" +
      " demain bonne femme pays langue plaît l'a mère depuis cet nuit leurs qu'on quelqu'un heures manger trois j'étais seul juste mieux l'ai combien parle" +
      " jours chien alors oui merci bonjour d'accord cinq t'as");
    // Not "nous nous voyons", "vous vous", "en en parlant", "si si", "que que"
    it.small = set("je de et à dans avec mais ma mon mes ta tes par sur des du au parce");
    it.early = set("tu il on le les un une c'est pour j'ai"); // "Prends le le matin", "J'en veux un un jour"; never "la la", "ton ton"
    it.rather = markers("ou plutôt");
    it.nots = set("pas jamais plus ni aucun aucune sans impossible");
    it.yes = set("oui ouais si");
    it.starts = set("je j'ai c'est il elle on tu nous vous ils y");
    it.stammered = set("je j'ai c'est");
    it.ums = set("euhh euhhh heu heuu hum humm ehm");
    it.corrections = markers("non attends|attends non|non attendez|attendez non|non enfin|enfin non");
    it.maybe = markers("non non|non|pardon|attends|attendez|désolé|désolée|plutôt|ou plutôt|non plutôt|enfin|je veux dire|non je veux dire|non pardon|pardon non|non désolé|désolé non|non désolée|désolée non|non excuse-moi|non excusez-moi");
    it.clear = markers("non non|non plutôt|enfin non|non pardon|pardon non|non désolé|non désolée");
    it.again = markers("non"); // "à cinq heures non à six heures"
    it.no = set("non");
    it.kinds = Arrays.asList(
      set("deux trois quatre cinq six sept huit neuf dix onze douze quinze vingt trente quarante cinquante soixante cent midi minuit"),
      set("lundi mardi mercredi jeudi vendredi samedi dimanche"),
      set("janvier février mars avril mai juin juillet août septembre octobre novembre décembre"),
      set("aujourd'hui demain hier après-demain avant-hier")
    );
    it.newLine = phrases("à la ligne|retour à la ligne");
    it.newParagraph = phrases("nouveau paragraphe|paragraphe suivant");
    it.scratch = phrases("effacer la dernière phrase|supprimer la dernière phrase");
    it.goOn = set("et que parce");
    it.noNames = set("alors puis quand même tout tous aussi maintenant elle nous vous ils elles ce ça ces cette qui quoi comment où peut-être après avant ici là c'était quelque");
  }

  static {
    final XgramTidyLanguage it = SPANISH;
    it.signs = set("los las qué tiene yo muy hay fue cuando estoy tengo eso hacer puede mucho tiempo quiero puedo gusta esto hace siempre cómo ahora mañana soy mejor hoy" +
      " trabajo años dijo dónde dinero verdad quién ellos voy había nadie tienes tú usted hombre hablar puedes noche eres todavía ayer después mí nuevo quiere" +
      " mismo hizo decir hecho tenía quieres perro también personas tienen muchos alguien agua cosas año sólo nosotros tus cuál ciudad niños tener gustaría" +
      " otra niño escuela tenemos nuestro habla mujer otro buen donde cuándo muchas buena podría puerta fuera allí cuánto nuestra hijo hermano aún cuenta casi" +
      " diez pueden nueva hacerlo algunos salir unos padres ustedes bueno fiesta estos miedo conmigo ahí mientras gracias entonces quien hermana llegar hijos" +
      " joven siento ojos dicho gustan ayuda fueron camino están hola ella tres sí aquí");
    // Not "que que" ("dice que que vengas"), "para para", "como como", "es es", "si si"
    it.small = set("de y en con por pero mi su del al porque");
    it.early = set("yo el la los las un una a lo tu"); // "Tengo a la una una reunión"
    it.rather = markers("digo");
    it.nots = set("no nunca ni jamás tampoco nadie nada sin imposible");
    it.yes = set("sí si");
    it.starts = set("yo quiero voy tengo estoy no es me se vamos creo");
    it.stammered = set("yo");
    it.ums = set("eh ehh ehhh ehm ehmm emm emmm eeh eeeh mmm mmmm");
    it.corrections = markers("espera no|no no espera");
    it.maybe = markers("no no|no|no espera|no espere|perdón|perdona|no perdón|perdón no|no perdona|perdona no|no disculpa|disculpa no|espera|digo|disculpa|mejor dicho|no mejor dicho|o mejor dicho|quiero decir|miento");
    it.clear = markers("no no|mejor dicho|o mejor dicho|no mejor dicho|no perdón|perdón no");
    it.again = markers("no espera"); // "El tren de las 5 no espera 10 minutos"
    it.no = set("no");
    it.kinds = Arrays.asList(
      set("dos tres cuatro cinco seis siete ocho nueve diez once doce quince veinte treinta cuarenta cincuenta sesenta cien mediodía medianoche"),
      set("lunes martes miércoles jueves viernes sábado domingo"),
      set("enero febrero marzo abril mayo junio julio agosto septiembre octubre noviembre diciembre"),
      set("hoy mañana ayer anteayer")
    );
    it.newLine = phrases("salto de línea");
    it.newParagraph = phrases("nuevo párrafo|párrafo nuevo|siguiente párrafo|punto y aparte");
    it.scratch = phrases("borrar la última frase|eliminar la última frase");
    it.goOn = set("y pero aunque");
    it.noNames = set("entonces luego cuando así todo todos también ahora muy no es esto eso esta este ese esa qué cómo quién donde después antes aquí ahí hay ya nos se me te");
  }

  static {
    final XgramTidyLanguage it = PORTUGUESE;
    it.signs = set("não você ele uma isso muito tem fazer minha são nós mas eles aqui há vocês tenho quem bem estão ainda tudo quer hoje acho sou tão pessoas até mim dele" +
      " livro preciso gosto melhor essa queria coisa ninguém também lhe trabalho tinha homem três dizer fez dinheiro às gosta francês lá pela assim senhor faz" +
      " amanhã elas ontem ficar mãe muitas precisa têm água suas alguém alguma inglês coisas deveria depois língua gostaria poderia muitos dias seja vezes" +
      " foram mulher fazendo ficou nossa nosso duas irmão manhã crianças pessoa qualquer aquele então estavam palavras quase aquilo algum fica senhora" +
      " trabalhar algumas disso certeza ideia nenhum minhas enquanto filho história olhos veio irmã num sair livros filhos escrever faça numa vão começou" +
      " criança muita sozinho embora coração ônibus jovem vejo estou pra foi em ela obrigado obrigada agora só quero pode ao com onde");
    // Not "o que que", "se se", "para para", "é é"
    it.small = set("o os as de do da um e em com por mas meu minha seu sua na no ao porque pra");
    it.early = set("eu ele ela você uma"); // "Eu liguei pra ele ele não atendeu"
    it.rather = markers("ou melhor|digo");
    it.nots = set("não nunca nem jamais nada ninguém sem impossível");
    it.yes = set("sim");
    it.starts = set("eu quero vou tenho estou não é a vamos acho");
    it.stammered = set("eu");
    it.ums = set("hum humm ahn ahnn ãh ãhn éh ehh ehm uhm");
    it.corrections = markers("espera não|não pera|pera não|não peraí|peraí não");
    it.maybe = markers("não não|não|não espera|desculpa|desculpe|perdão|não desculpa|desculpa não|não desculpe|desculpe não|não perdão|perdão não|não aliás|espera|pera|peraí|aliás|digo|ou melhor|quer dizer|quero dizer|minto");
    it.clear = markers("não não|não desculpa|não aliás|não pera");
    it.again = markers("não espera"); // "El tren de las 5 no espera 10 minutos"
    it.no = set("não");
    it.kinds = Arrays.asList(
      set("dois duas três quatro cinco seis sete oito nove dez onze doze quinze vinte trinta quarenta cinquenta sessenta cem meio-dia meia-noite"),
      set("segunda terça quarta quinta sexta segunda-feira terça-feira quarta-feira quinta-feira sexta-feira sábado domingo"),
      set("janeiro fevereiro março abril maio junho julho agosto setembro outubro novembro dezembro"),
      set("hoje amanhã ontem anteontem")
    );
    it.newLine = phrases("pular linha|pula linha|quebra de linha");
    it.newParagraph = phrases("novo parágrafo|próximo parágrafo");
    it.scratch = phrases("apagar a última frase|excluir a última frase");
    it.goOn = set("e mas");
    it.noNames = set("então depois quando assim tudo todos também agora muito não é isso isto esse essa este esta aquele que como quem onde antes aqui aí lá já nós a se me te gente");
  }

  static {
    final XgramTidyLanguage it = ITALIAN;
    it.signs = set("che sono io fare andiamo vado andate vanno questo più molto dove andare perché questa suo mio essere gli vero loro mia detto della avete lavoro fatto" +
      " ancora voglio hanno così qualcosa c'è sia chi piace tutto tutti abbiamo stato quello siamo delle nel soldi biblioteche vacanza vuole strade può" +
      " visitato bene oggi fabbriche bisogno anche parlare nella troppo studiare cimiteri francese adesso scuole ogni carriera già giorno domani mausolei" +
      " ristoranti sembra scuola tuo baracche ero niente stata università suoi quella ospedali vuoi fattorie grattacieli autostrade ponti amicizie lavorare" +
      " erano davvero favore sarà banche anni mangiare nulla qualcuno mattatoi negozi piacere vorrei avere nessuno cose dalla farlo negli meglio felice" +
      " viaggio dopo aveva persone senza l'ho letto miei presto nuovo andato vostro qua voleva stadi l'ha degli macchina volete dalle ciao grazie non però" +
      " cinque po' un'altra dell");
    // Not "che che", "se se ne va", "è è", "sì sì", "ci ci"
    it.small = set("il i di un e in con per ma del della al alla nel nella perché dal dalla");
    it.early = set("io lo gli le una a mio mia tuo tua"); // "all'una una riunione"; never "la la", "uno uno" (a result)
    it.rather = markers("o meglio");
    it.nots = set("non mai né nessuno niente nulla senza impossibile");
    it.yes = set("sì si");
    it.starts = set("io voglio vado ho sono non è mi si andiamo credo");
    it.stammered = set("io");
    it.ums = set("ehm ehmm uhm mmm mmmm ehmmm");
    it.corrections = markers("no aspetta|aspetta no|no aspettate");
    it.maybe = markers("no no|no|scusa|scusate|scusami|no scusa|scusa no|no scusate|scusate no|no scusami|scusami no|no volevo dire|no cioè|aspetta|anzi|no anzi|anzi no|o meglio|voglio dire|no voglio dire");
    it.clear = markers("no no|anzi|no anzi|anzi no|no scusa");
    it.no = set("no");
    it.kinds = Arrays.asList(
      set("due tre quattro cinque sei sette otto nove dieci undici dodici quindici venti trenta quaranta cinquanta sessanta cento mezzogiorno mezzanotte"),
      set("lunedì martedì mercoledì giovedì venerdì sabato domenica"),
      set("gennaio febbraio marzo aprile maggio giugno luglio agosto settembre ottobre novembre dicembre"),
      set("oggi domani ieri dopodomani")
    );
    it.newLine = phrases("nuova riga|a capo|riga nuova|prossima riga");
    it.newParagraph = phrases("nuovo paragrafo|prossimo paragrafo");
    it.scratch = phrases("cancellare l'ultima frase|eliminare l'ultima frase");
    it.goOn = set("e ma quindi");
    it.noNames = set("allora poi quando così tutto tutti anche adesso ora non è questo questa quello quella che chi come dove dopo prima qui lì già noi si mi ti ci forse");
  }

  static {
    final XgramTidyLanguage it = TURKISH;
    it.foreign = "əêẍ"; // Azerbaijani, Kurdish
    it.signs = set("bir bu için çok onu onun daha değil kadar bunu iyi şey olduğunu zaman mı benim hiç neden gibi beni sadece söyledi nasıl burada onlar önce etti yok" +
      " yardım istiyorum gerçekten biz hakkında biraz musun olarak lütfen misin büyük şimdi sonra fazla üç iki oldu bugün dün şeyi gün nereliydi asla kız" +
      " yapmak bütün hiçbir güzel hâlâ gece uzun geri zorunda aldı bunun nereli sanırım başka bize nerede görünüyor verdi değilim etmek biliyorum yıl vardı" +
      " onunla hangi biliyor doğru erkek sık yarın artık birlikte istiyor kötü herkes tekrar şu geldi gitti gitmek hafta kişi eve yemek olacak onları iş" +
      " onların yaptı olmak olan biri tüm birkaç kimse ilk oldukça orada kendi aynı adam olur küçük kabul gerekiyor hava geç onlara bizim bazı düşünüyor" +
      " ediyorum istedi miyim mutlu evet hayır mü siz tamam teşekkürler gel git beş kaç olsun");
    // Not "bir bir" (one by one), "çok çok", "için için", "hem hem", "o o"
    it.small = set("ve ama ile çünkü eğer");
    it.early = set("ben sen biz siz bu senin bizim");
    it.meant = "ol.*"; // "Siz siz olun", "ben ben olalı"
    it.nots = set("değil asla hiç yok");
    it.yes = set("evet");
    it.starts = set("ben bu biz benim");
    it.stammered = set("ben");
    it.ums = set("ıı ııı ıııı iıı iııı ııh ıh ımm eee eeee ehm");
    it.corrections = markers("yok bekle|bekle yok|hayır bekle|bekle hayır|hayır dur|dur hayır|yok dur|dur yok");
    it.maybe = markers("hayır hayır|hayır|yok yok|yok|yok hayır|hayır yok|pardon|bekle|dur|daha doğrusu|özür dilerim|hayır pardon|pardon hayır|yok pardon|pardon yok|hayır özür dilerim|özür dilerim hayır");
    it.clear = markers("hayır hayır|yok yok|yok hayır|hayır yok|daha doğrusu|hayır pardon|yok pardon");
    it.no = set("hayır yok");
    it.kinds = Arrays.asList(
      set("bir iki üç dört beş altı yedi sekiz dokuz on yirmi otuz kırk elli altmış yüz"),
      set("pazartesi salı çarşamba perşembe cuma cumartesi pazar"),
      set("ocak şubat mart nisan mayıs haziran temmuz ağustos eylül ekim kasım aralık"),
      set("bugün yarın dün")
    );
    it.newLine = phrases("yeni satır|alt satır|alt satıra geç|sonraki satır");
    it.newParagraph = phrases("yeni paragraf|sonraki paragraf");
    it.scratch = phrases("son cümleyi sil");
    it.goOn = set("ve eğer");
    it.noNames = set("sonra şimdi böyle öyle her hepsi o bir çok nasıl neden ne kim nerede burada orada belki yani zaten daha");
  }

  static {
    final XgramTidyLanguage it = INDONESIAN;
    it.signs = set("aku tidak yang saya itu ini kamu akan apa bisa ada dengan adalah untuk kami kita dari sudah mereka apakah pergi ingin orang bahasa tahu lebih suka hari" +
      " dalam sangat kau harus makan sedang punya banyak sini tahun pernah jangan rumah semua seorang melihat bukan telah datang tinggal masih kalau belajar" +
      " buku seperti melakukan sekarang siapa sebuah berapa baik saja satu menjadi tidur memiliki belum karena waktu dua bahwa juga anak baru kalian tolong" +
      " sekali tiga jam berbicara hanya malam dapat kenapa terlalu membeli bagaimana mungkin selalu bekerja kemarin sakit bermain tentang sampai sendiri besar" +
      " lakukan perlu salah lalu setiap jika daripada hidup sesuatu besok uang membaca mulai sekolah terjadi atau atas tapi beberapa ketika kembali kepada" +
      " membuat selama mengapa terlihat lain tempat bertemu minum depan merasa lama dunia kucing nggak enggak gak nanti terima kasih selamat pagi lima enam");
    // Not "itu itu saja", "ini ini", "dia dia", "sama sama"
    it.small = set("yang dan di ke dari untuk dengan karena tapi tetapi pada");
    it.early = set("saya aku kamu kami kita mereka"); // "Kalau kamu sayang aku aku juga"; never "kalau kalau" (in case)
    it.nots = set("tidak nggak enggak gak ga bukan belum jangan tak ngga engga ndak gabisa");
    it.yes = set("ya iya bisa benar betul boleh");
    it.starts = set("saya aku kami kita");
    it.ums = set("eee eeee ee emm emmm ehm ehmm");
    it.corrections = markers("bukan tunggu|tunggu bukan|eh bukan|bukan eh|eh salah|eh tunggu|eh nggak|eh enggak|eh tidak|eh maksudku|eh maksud saya");
    it.maybe = markers("bukan bukan|bukan|maaf bukan|bukan maaf|eh maaf|maaf salah|salah maaf|bukan maksudku|bukan maksud saya|maaf|tunggu|maksud saya|maksudku|eh|nggak|enggak|tidak");
    it.clear = markers("bukan bukan|eh|eh salah|eh bukan|eh maaf");
    it.no = set("bukan tidak nggak enggak");
    it.kinds = Arrays.asList(
      set("satu dua tiga empat lima enam tujuh delapan sembilan sepuluh sebelas seratus"),
      set("senin selasa rabu kamis jumat jum'at sabtu minggu ahad"),
      set("januari februari maret april mei juni juli agustus september oktober november desember"),
      set("besok kemarin lusa")
    );
    it.newLine = phrases("baris baru|ganti baris|baris berikutnya");
    it.newParagraph = phrases("paragraf baru|alinea baru|paragraf berikutnya");
    it.scratch = phrases("hapus kalimat terakhir|hapus kalimat tadi|padam ayat terakhir");
    it.goOn = set("dan tetapi karena kalau jika atau");
    it.noNames = set("jadi lalu terus semua juga sekarang sangat tidak ini itu dia ada apa siapa bagaimana setelah sebelum di sini sana sudah belum mungkin nanti");
  }

  static {
    final XgramTidyLanguage it = RUSSIAN;
    it.foreign = "іїєґўқғңөұүһәҷҳӣӯјљњћђѓќџ"; // Ukrainian, Belarusian, Kazakh, Tatar, Tajik, Serbian, Macedonian
    it.signs = set("что это меня его чтобы тебя был очень всё есть её когда если ещё ему нет почему сказал больше только этого здесь может сегодня надо этом кто будет этот" +
      " никогда быть ничего сделать чем сейчас сколько должен пожалуйста время всегда себя делать со об были знал эту хочешь хочет лучше хорошо сказать" +
      " нравится знает сделал можно слишком говорит видел эта никто этой человек можешь лет помочь ней времени тобой своей думал неё что-то эти немного вот" +
      " должны хотите домой пойти свои знаешь чего денег теперь деньги жизнь пока этим любит несколько тоже всего действительно идти жизни туда чём раньше" +
      " отец всех какой каждый стоит поговорить кажется дождь тот моей потому дверь понимаю своего вопрос купить живёт уверен знать найти совсем быстро" +
      " что-нибудь из-за когда-нибудь тем зачем думаешь спасибо который кофе еще привет ее пять шесть часов");
    // Not "что что", "как как", "да да", "но но", "так так"
    it.small = set("в на с и а у к по из для если чтобы потому когда");
    it.early = set("я ты мы вы он они мой моя это мне"); // "Я не знаю где он он не отвечает"
    it.nots = set("не ни нельзя никогда нет нету некогда невозможно без");
    it.yes = set("да");
    it.starts = set("я мы он она это мне у меня надо");
    it.stammered = set("я");
    it.ums = set("э ээээ эмм эммм мм ммм мммм эм-м э-э э-э-э");
    it.corrections = markers("нет подожди|подожди нет|нет подождите|нет погоди|погоди нет|нет постой|постой нет|нет стоп|стоп нет|нет точнее|нет вернее|ой нет|нет ой");
    it.maybe = markers("нет нет|нет|точнее|вернее|ой|извини|извините|прости|стоп|подожди|погоди|скорее|точнее сказать|вернее сказать|ошибся|ошиблась|нет извини|извини нет|нет извините|извините нет|нет прости|прости нет");
    it.clear = markers("нет нет|точнее|вернее|ой нет|нет вернее|нет точнее|ой|нет извини|нет извините|нет прости");
    it.again = markers("нет"); // "в пять нет в шесть"
    it.no = set("нет");
    it.kinds = Arrays.asList(
      set("один одна два две три четыре пять шесть семь восемь девять десять одиннадцать двенадцать пятнадцать двадцать тридцать сорок пятьдесят шестьдесят сто " +
        "двух трёх трех четырёх четырех пяти шести семи восьми девяти десяти двум трём трем четырём четырем полдень полночь"),
      set("понедельник вторник среда среду четверг пятница пятницу суббота субботу воскресенье понедельника вторника среды четверга пятницы субботы воскресенья"),
      set("январь февраль март апрель май июнь июль август сентябрь октябрь ноябрь декабрь января февраля марта апреля мая июня июля августа сентября октября ноября декабря " +
        "январе феврале марте апреле мае июне июле августе сентябре октябре ноябре декабре"),
      set("сегодня завтра вчера послезавтра позавчера")
    );
    it.newLine = phrases("новая строка|с новой строки|следующая строка");
    it.newParagraph = phrases("новый абзац|с нового абзаца|следующий абзац|с красной строки");
    it.scratch = phrases("удалить последнее предложение|стереть последнее предложение");
    it.goOn = set("и если или хотя");
    it.noNames = set("тогда потом когда даже всё все так также теперь очень не это этот эта что как кто где после до здесь там уже ещё еще можно надо нет да просто она оно его её их ее");
  }

  static {
    final XgramTidyLanguage it = ARABIC;
    it.foreign = "پچگژکیٹڈڑںےہھەێۆڕڵۇۈۋېىە".replace("ى", ""); // Persian, Urdu, Kurdish, Uyghur; "ى" is Arabic
    it.signs = set("في أن لا كان هل على إلى لم هذا هو أنا لقد ذلك هي عن هذه كل كانت أنت أين لماذا هنا هناك مع ليس ماذا كنت لي إن تلك شيء لن يا أريد اليوم كيف أي لك ريمة" +
      " يحب الذي المنزل يجب نحن إنه عليك أحد يريد يكن الكثير الأمازيغية أحب لدي كي بعض أنه علي التي أبدا بحاجة فضلك يوم أخرى أعرف تريد كذلك الماء الوقت شيئا" +
      " أكثر أليس عند إنها كم بدأ سكورة المدرسة ذهب كثيرا تعرف حتى العمل لست له غير الله عندما يعرف الكتاب أستطيع لديك متى الباب المال يكون يانّي قال الأمر" +
      " تعلم لديه الناس بذلك يعلم بسرعة إذا أو حياة يبدو ليست عليه يمكن منذ اللغة ذهبت لدى منّاد تحب سيارة يوجد الحافلة سوف يمكنك غدا غدًا مش عشان ليش وين انت" +
      " لكن لأن شكرا مرحبا عليكم نعم الساعة خمسة ستة ثم اللي ايش كده احنا يعني");
    // Not "من من" (who of), "ما ما", "هو هو" (the same), "كل كل"
    it.small = set("إلى أن إن مع لكن لأن إذا يعني عن");
    it.early = set("أنا هذا هذه"); // never "في في" (there is in)
    it.nots = set("لا ما مش مو ليس ليست لست لن لم مافي ماكو ماقدر ماعندي مستحيل بدون");
    it.yes = set("نعم أيوه ايوه ايوا اي");
    it.starts = set("أنا كنت أريد اريد بدي عايز ابغى هو هي احنا نحن");
    it.stammered = set("أنا");
    it.ums = set("امم اممم امممم إمم إممم ممم مممم همم هممم");
    it.corrections = markers("لا انتظر|انتظر لا|لا انتظري|لا استنى|استنى لا|لا استنا|لا لحظة|لحظة لا");
    it.maybe = markers("لا لا|لا|قصدي|أقصد|اقصد|عفوا|عفوًا|آسف|اسف|سوري|لحظة|لا آسف|آسف لا|لا اسف|لا آسفة|لا عفوا|عفوا لا|لا عفوًا|عفوًا لا|لا سوري|سوري لا|لا قصدي|لا بل");
    it.clear = markers("لا لا|لا بل|لا قصدي|لا آسف|لا عفوا|لا عفوًا|لا سوري");
    it.no = set("لا");
    it.kinds = Arrays.asList(
      set("واحد اثنين اثنان إثنين ثلاثة ثلاث أربعة اربعة أربع اربع خمسة خمس ستة ست سبعة سبع ثمانية ثماني تسعة تسع عشرة عشر عشرين ثلاثين أربعين خمسين مئة مية " +
        "الواحدة الثانية الثالثة الرابعة الخامسة السادسة السابعة الثامنة التاسعة العاشرة"),
      set("الاثنين الإثنين الثلاثاء الأربعاء الاربعاء الخميس الجمعة السبت الأحد الاحد"),
      set("يناير فبراير مارس أبريل ابريل مايو يونيو يوليو أغسطس اغسطس سبتمبر أكتوبر اكتوبر نوفمبر ديسمبر"),
      set("اليوم غدا غدًا بكرة بكرا أمس امبارح")
    );
    it.newLine = phrases("سطر جديد|السطر التالي");
    it.newParagraph = phrases("فقرة جديدة|الفقرة التالية");
    it.scratch = phrases("حذف آخر جملة|حذف اخر جملة|حذف الجملة الأخيرة");
    it.goOn = set("و لكن لأن إذا أو ثم أن");
  }

  static {
    final XgramTidyLanguage it = PERSIAN;
    it.foreign = "ٹڈڑںےہھەێۆڕڵۇۈۋېەيك"; // Urdu, Kurdish, Uyghur, Arabic
    it.signs = set("را است به از او در که یک می آن این با برای شما دارد کرد بود آیا باید تو نیست کند چه هر دوست هستند کنم تا هیچ می‌کند خود شد همه کسی زندگی کار نمی دارم" +
      " کردن آنها خیلی چیزی کنید خوب اگر شده چیز نه دو می‌شود کن شود اما انجام همیشه روی بر خواهد آدم باشد دست فکر کردم آب مرا هستم بیشتر روز لطفا خانه بسیار" +
      " کتاب خواهم های دیگر داد دارند ای ندارد امروز صحبت یا می‌کنند یاد پول هرگز راه انسان سال وقتی ساعت تنها مانند زبان تمام می‌کنم اینجا کنی داشت حرف بهتر" +
      " کنند خوبی چرا کمک بزرگ کنیم قرار پیش آنچه ام مرد بازی اش شدن زیادی پیدا داشته کرده عشق زمان باز اندازه بودم دنیا حقیقت بی رو بار فردا هست داری میشه چی" +
      " کجا کی ممنون مرسی بله ولی دیگه هنوز پنج شش آنجا دیروز");
    // Not "به به" (wow), "با با" (dad), "در در" (in the door), "تو تو" (in you), "ما ما"
    it.small = set("از که را برای ولی اگر و");
    it.early = set("من این شما"); // never "رو رو" (the ... on)
    it.meant = "(نکن|می‌کن|میکن|نمی‌کن|نمیکن|کرد).*"; // "من من نکن" (don't stammer)
    it.nots = set("نه نیست نیستم نیستی ندارم نداری نداره ندارد هیچ هرگز");
    it.yes = set("بله آره اره");
    it.starts = set("من می‌خوام میخوام ما این");
    it.stammered = set("من");
    it.ums = set("امم اممم امممم ممم مممم اوم اومم");
    it.corrections = markers("نه صبر کن|صبر کن نه|نه وایسا|وایسا نه|نه اشتباه گفتم");
    it.maybe = markers("نه نه|ببخشید|نه ببخشید|ببخشید نه|نه معذرت می‌خوام|نه منظورم|منظورم|منظورم اینه|صبر کن|وایسا|اشتباه گفتم"); // "نه" by itself is nine too
    it.clear = markers("نه ببخشید|ببخشید نه");
    it.kinds = Arrays.asList(
      set("یک دو سه چهار پنج شش هفت هشت ده یازده دوازده پانزده بیست سی چهل پنجاه شصت صد"),
      set("شنبه یکشنبه یک‌شنبه دوشنبه سه‌شنبه چهارشنبه پنجشنبه پنج‌شنبه جمعه"),
      set("فروردین اردیبهشت خرداد تیر مرداد شهریور مهر آبان آذر دی بهمن اسفند"),
      set("امروز فردا دیروز پس‌فردا امشب")
    );
    it.newLine = phrases("سطر جدید|سر خط");
    it.newParagraph = phrases("پاراگراف جدید|بند جدید|پاراگراف بعدی");
    it.scratch = phrases("پاک کردن جمله آخر|پاک کردن جمله‌ی آخر|حذف جمله آخر");
    it.goOn = set("و ولی اما چون اگر یا");
  }

  /** The first one is taken when two are as likely. */
  static final List<XgramTidyLanguage> ALL = Arrays.asList(OURS, GERMAN, FRENCH, SPANISH, PORTUGUESE, ITALIAN, TURKISH, INDONESIAN, RUSSIAN, ARABIC, PERSIAN);
}
