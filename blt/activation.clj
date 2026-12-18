;; When the watched player starts playing: send the current key again (also handy with Simulate → Activation).
(when-let [k (or ((:parse-key @locals) track-key) (:last-key @locals))]
  (when ((:send-key @locals) trigger-output trigger-channel k)
    (swap! locals assoc :last-key k)))
