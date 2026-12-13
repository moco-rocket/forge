# Boros Giox: 100-game variant evaluation

Engine commit: defabbff4a4faf6b18ab3cfc853a1b6a47708e3b. Same 25 seeds (46-70), both seat and play/draw assignments, heuristic AI, no sideboard. Baseline 70/100; Torch the Tower +2 / Boltwave -2: 66/100; Stadium Headliner +2 / Gandalf, Goblins' Bane -2: 62/100. All 200 candidate games completed and batch logs revalidated. Neither candidate advances. Descriptive seed-cluster bootstrap intervals are not confirmatory significance tests. One opponent list only; Forge AI results are not empirical tournament win rates.

Deck SHA256:
- baseline afc0e4fce0687bff7097e361fa3b20bdb99e1129d3bd6e5595770d06a57f9e0c
- opponent 3b5a332a97e2a86702f9d028063523935d4b786800a3d3fc79fd8c08042e6ba2
- torch cea73c5c11ced6a324e41e9d7b53afa4002f26040b3d8f00ff187211d64a4a5a
- headliner 00d32aeff847d3038d561c01e6255d47d773b9d82198a5a915f9d3e656cc9cf5

```json
{
  "torch": {
    "summary": {
      "boros-giox.dck": {
        "valid": 100,
        "invalid": 0,
        "wins": 66,
        "losses": 34,
        "draws": 0,
        "on_play": 50,
        "on_play_wins": 37,
        "on_draw": 50,
        "on_draw_wins": 29
      }
    },
    "effect": {
      "seeds": 25,
      "games": 100,
      "baseline_points": 70,
      "candidate_points": 66,
      "effect_pp": -4.0,
      "bootstrap_95_pp": [
        -12.0,
        4.0
      ],
      "improved_seeds": 4,
      "worsened_seeds": 5
    }
  },
  "headliner": {
    "summary": {
      "boros-giox.dck": {
        "valid": 100,
        "invalid": 0,
        "wins": 62,
        "losses": 38,
        "draws": 0,
        "on_play": 50,
        "on_play_wins": 34,
        "on_draw": 50,
        "on_draw_wins": 28
      }
    },
    "effect": {
      "seeds": 25,
      "games": 100,
      "baseline_points": 70,
      "candidate_points": 62,
      "effect_pp": -8.0,
      "bootstrap_95_pp": [
        -19.0,
        2.0
      ],
      "improved_seeds": 4,
      "worsened_seeds": 7
    }
  }
}
```
