param(
    [Parameter(ValueFromRemainingArguments = $true)]
    [string[]]$ArgsList
)

$scriptPath = Join-Path $PSScriptRoot "repo_search.py"
python $scriptPath search --corpus specs @ArgsList
