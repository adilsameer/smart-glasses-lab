"""Skills answer one question about the person the wearer keeps looking at.

To add one, put a file in this folder:

    from . import skill

    @skill("Shirt colour")
    def shirt(person):          # an RGB picture of that person, as a numpy array
        return "wearing blue"   # spoken aloud; None means "not sure"

Skills must not identify anyone. See the README.
"""
from collections.abc import Callable
from importlib import import_module
from pkgutil import iter_modules

import numpy as np

Skill = Callable[[np.ndarray], str | None]
SKILLS: dict[str, tuple[str, Skill]] = {}


def skill(label: str) -> Callable[[Skill], Skill]:
    def add(function: Skill) -> Skill:
        if function.__name__ in SKILLS or function.__name__ == "age":
            raise ValueError(f"There is already a skill called {function.__name__}")
        SKILLS[function.__name__] = (label, function)
        return function
    return add


for module in iter_modules(__path__):
    import_module(f"{__name__}.{module.name}")
