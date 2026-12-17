include(":app")

// Kit graphisme commun (sous-module Git, voir kit-graphisme-app/BRANCHER-LE-KIT.md) : couleurs, police et textes communs.
include(":kit-base")
project(":kit-base").projectDir = file("kit-graphisme-app/kit-base")
