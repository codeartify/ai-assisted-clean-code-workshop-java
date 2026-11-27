#!/usr/bin/env python3
"""Create an isolated, repeatable recording worktree; never reset an existing one."""
from pathlib import Path
from datetime import datetime, timezone
import argparse
import json
import shutil
import subprocess
import uuid


def git(repo, *args, capture=False):
    return subprocess.run(['git', '-C', str(repo), *args], check=True,
                          text=True, stdout=subprocess.PIPE if capture else None)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('run', choices=['A', 'B', 'C', 'D'])
    parser.add_argument('destination', type=Path)
    args = parser.parse_args()
    pack = Path(__file__).resolve().parent
    repo = Path(git(pack, 'rev-parse', '--show-toplevel', capture=True).stdout.strip())
    destination = args.destination.absolute()
    if destination.exists() or destination.is_symlink():
        parser.error('Destination already exists. Choose a fresh path; nothing was reset.')
    destination = destination.resolve()
    if destination == repo or repo in destination.parents:
        parser.error('Choose a sibling/outside directory so the agent sees only its run.')
    manifest = json.loads((pack / 'manifest.json').read_text())
    baseline = manifest['followup' if args.run == 'D' else 'baseline']
    available = subprocess.run(['git', '-C', str(repo), 'cat-file', '-e', baseline + '^{commit}'],
                               stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    if available.returncode:
        git(repo, 'fetch', '--no-tags', 'origin', baseline)
    git(repo, 'cat-file', '-e', baseline + '^{commit}')
    stamp = datetime.now(timezone.utc).strftime('%Y%m%dT%H%M%SZ')
    branch = f'recording/aha-{args.run.lower()}-{stamp}-{uuid.uuid4().hex[:6]}'
    git(repo, 'worktree', 'add', '-b', branch, str(destination), baseline)

    # Only operate below the fresh worktree created above.
    active_skills = destination / '.agents/skills'
    if active_skills.exists():
        shutil.rmtree(active_skills)
    for name in manifest['guidance'][args.run]:
        shutil.copytree(pack / 'guidance/skills' / name, active_skills / name)
    if args.run == 'C':
        instructions = destination / '.github/instructions'
        instructions.mkdir(parents=True, exist_ok=True)
        shutil.copy2(pack / 'guidance/instructions/software-design.instructions.md', instructions)
    recording = destination / '.recording'
    recording.mkdir()
    shutil.copy2(pack / ('TASK-D.md' if args.run == 'D' else 'TASK.md'), recording / 'TASK.md')
    shutil.copy2(pack / f'prompts/{args.run}.txt', recording / 'prompt.txt')
    shutil.copy2(pack / 'results/TEMPLATE.md', recording / 'RESULT.md')
    config = {'run': args.run, 'application_baseline': baseline, 'branch': branch,
              'pack_commit': git(repo, 'rev-parse', 'HEAD', capture=True).stdout.strip(),
              'skills': manifest['guidance'][args.run],
              'instructions': ['.github/instructions/software-design.instructions.md'] if args.run == 'C' else []}
    (recording / 'setup.json').write_text(json.dumps(config, indent=2) + '\n')
    agents = destination / 'AGENTS.md'
    allowed = ', '.join(config['skills']) or 'none'
    with agents.open('a') as f:
        f.write(f'\n## AHA recording {args.run}\n\nRead `.recording/TASK.md`. '
                f'For this exercise, the only additional repository skills are: {allowed}. '
                'Follow the explicit prompt and exercise restrictions above. '
                'Do not inspect reference branches or presenter comparison material.\n')
    git(destination, 'add', '-A')
    git(destination, '-c', 'user.name=Recording Setup', '-c',
        'user.email=recording-setup@localhost', 'commit', '-m',
        f'Prepare isolated AHA recording {args.run}')
    setup_commit = git(destination, 'rev-parse', 'HEAD', capture=True).stdout.strip()
    print(f'\nReady: {destination}\nBranch: {branch}\nApplication baseline: {baseline}'
          f'\nSetup commit: {setup_commit}\nSkills: {allowed}'
          '\nOpen this worktree in a fresh agent session and paste .recording/prompt.txt.')


if __name__ == '__main__':
    main()
