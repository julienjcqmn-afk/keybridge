;; Sends the key whenever the watched player's track has a different key than the one sent last.
(when-let [k ((:parse-key @locals) track-key)]
  (when (not= k (:last-key @locals))
    (when ((:send-key @locals) trigger-output trigger-channel k)
      (swap! locals assoc :last-key k))))
