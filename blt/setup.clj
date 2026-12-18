;; Keybridge for Beat Link Trigger: sends the key of the watched player's track as two MIDI CCs.
;; ===== Settings: change the numbers below, then click Update =====
(swap! locals merge
       {:key-cc      20     ; CC that carries the key (root note)
        :scale-cc    21     ; CC that carries the scale
        :key-values  :direct ; :direct = 0-11, one number per key; :spread = spread over 0-127 (for a parameter mapped in Ableton)
        :key-steps   12     ; with :spread: how many keys the plug-in's list has
        :first-note  0      ; the key that gets value 0: 0 = C, 1 = C#, … 9 = A, 11 = B
        :major-value 0      ; value on the scale CC for major
        :minor-value 1      ; value on the scale CC for minor
        :last-key    nil})

;; ===== How it works (no need to change) =====
(let [notes   {"C" 0 "B#" 0 "C#" 1 "DB" 1 "D" 2 "D#" 3 "EB" 3 "E" 4 "FB" 4 "E#" 5 "F" 5 "F#" 6 "GB" 6
               "G" 7 "G#" 8 "AB" 8 "A" 9 "A#" 10 "BB" 10 "B" 11 "CB" 11}
      camelot [[8 11] [3 6] [10 1] [5 8] [0 3] [7 10] [2 5] [9 0] [4 7] [11 2] [6 9] [1 4]]
      parse   (fn [label]  ; "Am", "F#m", "Db" (Classic) or "8A", "12B" (Alphanumeric) → {:root 0-11 :minor bool}
                (when-let [s (some-> label str clojure.string/trim not-empty)]
                  (if-let [[_ n l] (re-matches #"(?i)(\d{1,2})\s*([AB])" s)]
                    (let [n (Long/parseLong n)]
                      (when (<= 1 n 12)
                        (let [minor (= "A" (clojure.string/upper-case l))]
                          {:root ((camelot (dec n)) (if minor 0 1)) :minor minor})))
                    (when-let [[_ note acc more] (re-matches #"([A-Ga-g])([#b♯♭]?)\s*(.*)" s)]
                      (when-let [root (notes (clojure.string/upper-case (str note ({"♯" "#" "♭" "b"} acc acc))))]
                        (let [more (clojure.string/trim more)]
                          (cond (re-matches #"m|(?i:min|minor)" more) {:root root :minor true}   ; "m" minor, "M" major
                                (re-matches #"|M|(?i:maj|major)" more) {:root root :minor false})))))))
      value   (fn [cfg k]
                (let [i (mod (- (:root k) (:first-note cfg)) 12)
                      steps (:key-steps cfg)]
                  (cond (not= :spread (:key-values cfg)) i
                        (<= steps 1) 0
                        :else (Math/round (/ (* (min i (dec steps)) 127.0) (dec steps))))))
      send    (fn [output channel k]
                (let [cfg @locals]
                  (when output
                    (midi/midi-control output (:key-cc cfg) (value cfg k) (dec channel))
                    (midi/midi-control output (:scale-cc cfg) (if (:minor k) (:minor-value cfg) (:major-value cfg))
                                       (dec channel))
                    true)))]
  (swap! locals assoc :parse-key parse :key-value value :send-key send))
