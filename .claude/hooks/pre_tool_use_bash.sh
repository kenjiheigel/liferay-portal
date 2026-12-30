#!/usr/bin/env bash

set -o errexit
set -o nounset
set -o pipefail

function main {
	local gate="$(git rev-parse --show-toplevel 2> /dev/null)/.claude/skills/pr/scripts/wording_gate.sh"

	if [[ ! -f ${gate} ]]
	then
		return
	fi

	_COMMANDS=$(_get_commands)

	if _has_command "git( -[Cc] [^ ]+| -[^ ]+)* push"
	then
		_deny "Push only with \"bash ${gate} push [--force-with-lease] [--remote <name>]\", which first checks the message of every commit the push publishes."
	fi

	if _has_command "gh pr create" ||
	   _has_command "gh pr edit.* (--body|--title|-F|-b|-t)" ||
	   _has_command "gh api.*/pulls/?[^/ ]*( .*)? (--field|--input|--raw-field|-F|-f)"
	then
		_deny "Create a pull request only with the \"pr\" skill, and change its title or body only with \"bash ${gate} edit\", since both check the text first."
	fi
}

function _deny {
	echo "${1} The check guards against mistakes, so do not get around it another way." >&2

	exit 2
}

function _get_commands {
	local commands

	commands=$(jq --raw-output ".tool_input.command")
	commands=$(echo "${commands}" | sed -e "/<<.*EOF/,/EOF/{/EOF/!d;}")
	commands=$(echo "${commands}" | tr "\n\t" "; ")
	commands=$(echo "${commands}" | sed -e "s/\\\\;/ /g")
	commands=$(echo "${commands}" | tr "&;(" "\n")

	echo "${commands}" | sed -e "/ push.* --delete/d" -e "/ push.* --dry-run/d"
}

function _has_command {
	grep --extended-regexp --quiet "^[^\"'#]*${1}" <<< "${_COMMANDS}"
}

main "${@}"